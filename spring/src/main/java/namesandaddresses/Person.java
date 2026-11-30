package namesandaddresses;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import org.springframework.data.jpa.domain.AbstractPersistable;

/**
 * Henkilö-entiteetti (entity), taulu "person".
 */
@Entity
public class Person extends AbstractPersistable<Long> {

    private String firstName;   // sarake first_name (naming strategy muuntaa)
    private String lastName;    // sarake last_name

    // TÄRKEÄ: JPA:n oletus @ManyToOne-suhteelle on EAGER. Alkuperäisessä
    // esimerkissä oletus oli voimassa. Tässä se on vaihdettu LAZYksi, koska
    // se on yleinen suositus ja koska silloin hakustrategia valitaan
    // kyselykohtaisesti (EntityGraph, JOIN FETCH, batch fetching).
    //
    // LAZY tarkoittaa, että Hibernate antaa address-kenttään välittäjäolion
    // (proxy). Oikea osoite haetaan omalla SELECT-kyselyllä vasta, kun proxyn
    // metodia (esim. getStreet()) kutsutaan.
    // Huom: myös EAGER aiheuttaa N+1-ongelman, jos kysely ei tee JOINia!
    @ManyToOne(fetch = FetchType.LAZY)
    private Address address;

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public Address getAddress() {
        return address;
    }
}
