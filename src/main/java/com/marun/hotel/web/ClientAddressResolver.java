package com.marun.hotel.web;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigInteger;
import java.net.InetAddress;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Giriş denemesi sınırı için istemci adresi. {@code X-Forwarded-For} başlığına yalnızca istek güvenilir bir
 * proxy'den (Next.js sunucusu) geldiyse güvenilir; aksi halde herkes başlığı değiştirerek sınırı aşabilirdi.
 */
@Component
public class ClientAddressResolver {

    /** @param trustedProxies IP adresi veya CIDR bloğu, ör. {@code 127.0.0.1}, {@code 172.16.0.0/12} */
    @ConfigurationProperties(prefix = "app.web")
    public record Properties(List<String> trustedProxies) {

        public Properties {
            trustedProxies = trustedProxies == null ? List.of() : List.copyOf(trustedProxies);
        }
    }

    private final List<Block> trusted;

    public ClientAddressResolver(Properties properties) {
        this.trusted = properties.trustedProxies().stream().map(String::strip).filter(s -> !s.isEmpty())
                .map(Block::parse).toList();
    }

    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank() || !isTrusted(remote)) {
            return remote;
        }
        // Next.js kendi gördüğü istemciyi ekler; en sondaki girdi ona aittir.
        String[] hops = forwarded.split(",");
        String client = hops[hops.length - 1].strip();
        return client.isEmpty() ? remote : client;
    }

    boolean isTrusted(String address) {
        try {
            InetAddress ip = InetAddress.ofLiteral(address);
            return trusted.stream().anyMatch(b -> b.contains(ip));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private record Block(BigInteger network, int prefix, int bits) {

        static Block parse(String value) {
            String[] parts = value.split("/");
            InetAddress address = literal(parts[0]);
            int bits = address.getAddress().length * 8;
            int prefix = parts.length == 2 ? Integer.parseInt(parts[1]) : bits;
            if (prefix < 0 || prefix > bits) {
                throw new IllegalArgumentException("Geçersiz CIDR: " + value);
            }
            return new Block(masked(address, prefix, bits), prefix, bits);
        }

        boolean contains(InetAddress ip) {
            return ip.getAddress().length * 8 == bits && masked(ip, prefix, bits).equals(network);
        }

        private static BigInteger masked(InetAddress address, int prefix, int bits) {
            BigInteger value = new BigInteger(1, address.getAddress());
            return value.shiftRight(bits - prefix);
        }

        private static InetAddress literal(String value) {
            try {
                return InetAddress.ofLiteral(value.strip());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Geçersiz IP adresi: " + value, e);
            }
        }
    }
}
