package namesandaddresses;

import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import java.util.List;
import org.springframework.data.jpa.domain.AbstractPersistable;

/**
 * Osoite-entiteetti (entity), taulu "address".
 *
 * AbstractPersistable antaa id-kentän (@Id) valmiina, kuten kurssin
 * esimerkeissä.
 */
@Entity
public class Address extends AbstractPersistable<Long> {

    private String street;

    // Käänteinen puoli (inverse side) suhteesta. Viiteavain on person-taulussa,
    // siksi mappedBy. @OneToMany on oletuksena LAZY.
    @OneToMany(mappedBy = "address")
    private List<Person> persons;

    public String getStreet() {
        return street;
    }

    public void setStreet(String street) {
        this.street = street;
    }

    public List<Person> getPersons() {
        return persons;
    }
}
