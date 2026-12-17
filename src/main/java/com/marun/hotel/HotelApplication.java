package com.marun.hotel;

import java.util.Locale;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HotelApplication {

    public static void main(String[] args) {
        // Türkçe yerel ayarda "I".toLowerCase() noktasız "ı" verir; kütüphanelerin ürettiği SQL ve
        // anahtar adları bozulur (örneğin Hibernate'in MIN fonksiyonu "mın" olur). Türkçe metin
        // işlemleri locale'i açıkça verir (CityKey).
        Locale.setDefault(Locale.ROOT);
        SpringApplication.run(HotelApplication.class, args);
    }
}
