package net.dabaiyun.ikuairouter;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.dabaiyun.ikuairouter.Action.ResponseShow;
import net.dabaiyun.ikuairouter.Entity.*;
import net.dabaiyun.ikuairouter.Entity.sysstat.SystemStatus;
import net.dabaiyun.ikuairouter.Exception.IkuaiRouterException;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ResponseCompatibilityTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ObjectNode wan = mapper.createObjectNode().put("interface", "wan1").put("ip_addr", "192.0.2.1");
    private final ObjectNode dhcp = mapper.createObjectNode().put("interface", "lan1").put("lease", 60);
    private IkuaiRouter router;

    @Before
    public void setUp() throws Exception {
        router = new IkuaiRouter("localhost", 80, false, "", "", false);
        router.setRouterAgent(new RouterAgent() {
            @Override
            public ResponseShow getInterfaceSnapshoot() {
                return response("snapshoot_wan", wan);
            }

            @Override
            public ResponseShow getDHCPServers() {
                return response("data", dhcp);
            }
        });
    }

    private ResponseShow response(String key, JsonNode row) {
        ObjectNode data = mapper.createObjectNode();
        data.putArray(key).add(row);
        return new ResponseShow(10000, "", data.toString());
    }

    @Test
    public void unknownFieldsDoNotBreakExistingWanOrDhcpValues() throws Exception {
        wan.putObject("future_field").put("level", 1);
        dhcp.putArray("another_field").add("a");
        InterfaceWan w = router.getInterfaceWanList().get(0);
        assertEquals("wan1", w.getInter_face());
        assertEquals("192.0.2.1", w.getIp_addr());
        assertEquals(60, router.getDHCPServerByInterface("lan1").getLease());
        assertFalse(mapper.valueToTree(w).has("future_field"));
    }

    @Test
    public void allResponseEntitiesAcceptFutureFields() throws Exception {
        for (Class<?> model : List.of(DHCPHost.class, DHCPServer.class, DHCPStatic.class, EtherInfo.class,
                InterfaceCheck.class, InterfaceLan.class, InterfaceStream.class, InterfaceWan.class,
                LanHostInfo.class, NetMapping.class, OpenVPNServer.class, PPPOnline.class,
                PPPPackage.class, PPPUser.class, QosLimit.class, SystemStatus.class)) {
            assertNotNull(model.getSimpleName(), mapper.readValue("{\"future_field\":42}", model));
        }
    }

    @Test
    public void nestedStatusObjectsStillAcceptFutureFields() throws Exception {
        ObjectNode status = mapper.createObjectNode().put("uptime", 37);
        for (String name : List.of("memory", "online_user", "stream", "verinfo")) {
            status.putObject(name).put("future_field", 42);
        }
        SystemStatus parsed = mapper.treeToValue(status, SystemStatus.class);
        assertEquals(37, parsed.getUptime());
        assertNotNull(parsed.getMemory());
        assertNotNull(parsed.getOnlineUser());
        assertNotNull(parsed.getStream());
        assertNotNull(parsed.getVerinfo());
    }

    @Test
    public void newFirmwareWanFieldsRoundTrip() throws Exception {
        wan.put("bandmode", 0).put("ccid", "card").put("imei", "device")
                .put("isnr", "1").put("isp", "carrier").put("pcid", "cell")
                .put("power", "-70").put("qnw", "network");
        InterfaceWan parsed = router.getInterfaceWanList().get(0);
        assertEquals(Integer.valueOf(0), parsed.getBandmode());
        assertEquals("device", parsed.getImei());
        assertFieldsPreserved(wan, parsed);
    }

    @Test
    public void newFirmwareDhcpFieldsRoundTrip() throws Exception {
        dhcp.put("delay", 0).put("exclude_pool", "192.0.2.20").put("phy_ifnames", "eth0")
                .put("opt15", "example.test").put("opt28", "192.0.2.255").put("opt121", "route")
                .put("opt43", "legacy").put("opt67", "boot");
        for (int option : List.of(15, 28, 43, 60, 66, 67, 80, 119, 121, 125, 128, 138)) {
            dhcp.put("opt_type" + option, option);
        }
        DHCPServer parsed = router.getDHCPServerList().get(0);
        assertEquals(Integer.valueOf(0), parsed.getDelay());
        assertEquals(Integer.valueOf(67), parsed.getOpt_type67());
        assertEquals("boot", parsed.getOpt67());
        assertFieldsPreserved(dhcp, parsed);
    }

    private void assertFieldsPreserved(ObjectNode source, Object decoded) {
        JsonNode serialized = mapper.valueToTree(decoded);
        source.fields().forEachRemaining(e -> assertEquals(e.getKey(), e.getValue(), serialized.get(e.getKey())));
    }

    @Test
    public void missingOptionalFieldsAreNullAndNotWrittenToOlderFirmware() throws Exception {
        InterfaceWan w = router.getInterfaceWanList().get(0);
        DHCPServer d = router.getDHCPServerList().get(0);
        assertNull(w.getBandmode());
        assertNull(w.getImei());
        assertNull(d.getDelay());
        assertNull(d.getOpt_type43());
        assertNull(d.getExclude_pool());
        JsonNode oldWan = mapper.valueToTree(w);
        JsonNode oldDhcp = mapper.valueToTree(d);
        for (String key : List.of("bandmode", "ccid", "imei", "isnr", "isp", "pcid", "power", "qnw")) {
            assertFalse(key, oldWan.has(key));
        }
        for (String key : List.of("delay", "exclude_pool", "phy_ifnames", "opt15", "opt28", "opt121")) {
            assertFalse(key, oldDhcp.has(key));
        }
        oldDhcp.fieldNames().forEachRemaining(key -> assertFalse(key, key.startsWith("opt_type")));
        assertTrue(oldWan.has("comment"));
        assertTrue(oldDhcp.has("domain"));
    }

    @Test
    public void explicitNullAndEmptyStringRemainDistinctFromZero() throws Exception {
        wan.putNull("bandmode").put("isp", "");
        dhcp.putNull("opt_type43").put("opt_type67", 0);
        InterfaceWan w = router.getInterfaceWanList().get(0);
        DHCPServer d = router.getDHCPServerList().get(0);
        assertNull(w.getBandmode());
        assertEquals("", w.getIsp());
        assertNull(d.getOpt_type43());
        assertEquals(Integer.valueOf(0), d.getOpt_type67());
    }

    @Test
    public void invalidNewFieldTypesAreNotTreatedAsUnknown() {
        wan.putObject("bandmode").put("mode", 1);
        dhcp.put("opt_type43", "invalid");
        assertThrows(JsonMappingException.class, router::getInterfaceWanList);
        assertThrows(JsonMappingException.class, router::getDHCPServerList);
    }

    @Test
    public void missingResponseKeyStillFails() {
        router.setRouterAgent(new RouterAgent() {
            @Override
            public ResponseShow getInterfaceSnapshoot() {
                return response("wrong_key", wan);
            }
        });
        IkuaiRouterException error = assertThrows(IkuaiRouterException.class, router::getInterfaceWanList);
        assertTrue(error.getMessage().contains("snapshoot_wan"));
    }

    @Test
    public void malformedKnownFieldStillFails() {
        dhcp.putObject("lease").put("invalid", 1);
        assertThrows(JsonMappingException.class, router::getDHCPServerList);
    }
}
