package net.dabaiyun.ikuairouter.Entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import net.dabaiyun.ikuairouter.Util.IpAddrUtil;

@JsonIgnoreProperties(ignoreUnknown = true)
public class NetMapping {

    private int    id;
    private String wan_port;
    private String protocol;
    private String lan_addr;
    private String lan_port;

    @JsonProperty("interface")
    private String inter_face;

    private String enabled;
    private long   lan_addr_int;
    private String comment;

    /**
     * 来源IP限制。
     *
     * <p><b>默认空串是有意为之，请勿改回 null（v3.5.7 起）</b>：iKuai 的约定是
     * 「无来源限制 = 提交空字符串」（iKuai 网页编辑条目实测提交 {@code "src_addr":""}，
     * 其 dnat show 返回的全部条目 src_addr 也均为空串）。若保持 null，
     * Jackson 默认序列化会让 add/edit 请求携带 {@code "src_addr":null}，
     * iKuai 服务端会把它初始化为 {@code "userdata:"} —— 这是「用户自定义地址对象」
     * 引用语法，名字为空即引用一个不存在的空对象，匹配不到任何来源IP，
     * 结果是该条目<b>拒绝所有来源IP</b>，端口映射完全失效。</p>
     */
    private String src_addr = "";

    //Static Values

    public static class EnabledType {
        public static final String YES = "yes";
        public static final String NO  = "no";
    }

    public static class ProtocolType {
        public static final String TCP      = "tcp";
        public static final String UDP      = "udp";
        public static final String TCP_UDP  = "tcp+udp";
//        public static final String ANY      = "any";
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getWan_port() {
        return wan_port;
    }

    public void setWan_port(String wan_port) {
        this.wan_port = wan_port;
    }

    public String getProtocol() {
        return protocol;
    }

    public void setProtocol(String protocol) {
        this.protocol = protocol;
    }

    public String getLan_addr() {
        return lan_addr;
    }

    public void setLan_addr(String lan_addr) {
        this.lan_addr = lan_addr;
        // 自动同步 lan_addr_int（v3.5.7 起）：
        // iKuai 网页创建/编辑条目时总是提交真实换算值（实测 lan_addr=10.1.107.26 → lan_addr_int=167865114，
        // 标准 IP 大端换算），而本 SDK 调用方历来只设置 lan_addr 字符串、lan_addr_int 保持默认 0 提交。
        // iKuai 目前容忍 0，但网页与 API 提交格式不一致属同类隐患，统一在此自动计算，调用方零改动。
        // 解析失败（非纯IP、null 等）时宽容降级保持 0，不改变本 setter 不抛受检异常的契约；
        // 反序列化路径不受影响：JSON 中两个字段都有值，setLan_addr 先算一遍，
        // setLan_addr_int 再用服务器原始值覆盖，结果一致。
        if (lan_addr != null) {
            try {
                this.lan_addr_int = IpAddrUtil.parseIpFromStringToLong(lan_addr);
            } catch (Exception e) {
                // 非纯IP格式（如网段文本）无法换算，保持 0，交由 iKuai 侧处理
                this.lan_addr_int = 0;
            }
        }
    }

    public String getLan_port() {
        return lan_port;
    }

    public void setLan_port(String lan_port) {
        this.lan_port = lan_port;
    }

    public String getInter_face() {
        return inter_face;
    }

    public void setInter_face(String inter_face) {
        this.inter_face = inter_face;
    }

    public String getEnabled() {
        return enabled;
    }

    public void setEnabled(String enabled) {
        this.enabled = enabled;
    }

    public long getLan_addr_int() {
        return lan_addr_int;
    }

    public void setLan_addr_int(long lan_addr_int) {
        this.lan_addr_int = lan_addr_int;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getSrc_addr() {
        return src_addr;
    }

    public void setSrc_addr(String src_addr) {
        this.src_addr = src_addr;
    }

    @Override
    public String toString() {
        return "NetMapping{" +
                "id=" + id +
                ", wan_port='" + wan_port + '\'' +
                ", protocol='" + protocol + '\'' +
                ", lan_addr='" + lan_addr + '\'' +
                ", lan_port='" + lan_port + '\'' +
                ", inter_face='" + inter_face + '\'' +
                ", enabled='" + enabled + '\'' +
                ", lan_addr_int=" + lan_addr_int +
                ", comment='" + comment + '\'' +
                ", src_addr='" + src_addr + '\'' +
                '}';
    }
}
