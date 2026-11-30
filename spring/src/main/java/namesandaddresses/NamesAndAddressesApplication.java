package namesandaddresses;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Sovelluksen käynnistyspiste (entry point).
 *
 * @SpringBootApplication käynnistää komponenttien skannauksen (component scan)
 * ja automaattisen konfiguroinnin (auto-configuration). Muissa
 * ekosysteemeissä samat asiat kootaan käsin main-funktiossa: luodaan
 * tietokantayhteys, reititin (router) ja välikerrokset (middleware).
 */
@SpringBootApplication
public class NamesAndAddressesApplication {

    public static void main(String[] args) {
        SpringApplication.run(NamesAndAddressesApplication.class, args);
    }
}
