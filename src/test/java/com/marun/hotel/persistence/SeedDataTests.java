package com.marun.hotel.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.hotel.CityKey;
import java.sql.Connection;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

/** dev profilinin örnek verisi: iki kez çalıştırılabilmeli ve beklenen sayıda kayıt üretmeli. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SeedDataTests {

    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void seedIsRepeatableAndComplete() {
        runSeed();
        runSeed();

        assertThat(count("hotel_chain")).isEqualTo(2);
        assertThat(count("hotel")).isEqualTo(4);
        assertThat(count("room_type")).isEqualTo(12);
        assertThat(count("room")).isEqualTo(40);
        assertThat(count("pricing_rule")).isEqualTo(10);
        assertThat(count("room_type_amenity")).isEqualTo(4 * 15);
        assertThat(count("user_account")).isEqualTo(6);
        assertThat(count("role_assignment")).isEqualTo(6);
    }

    @Test
    void seedCityKeysMatchTheJavaRule() {
        runSeed();

        for (Map<String, Object> row : jdbc.queryForList("SELECT city, city_key FROM hotel")) {
            assertThat(row.get("city_key")).as(row.get("city").toString())
                    .isEqualTo(CityKey.of(row.get("city").toString()));
        }
    }

    private void runSeed() {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/dev/R__dev_seed.sql"));
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
