package namesandaddresses;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Tietovarasto (repository). Spring Data luo toteutuksen ajon aikana.
 *
 * Vastineet muissa esimerkeissä: Go/GORM db.Find(...),
 * Python/SQLAlchemy select(Person), Sequelize Person.findAll(),
 * Clojure: next.jdbc + HoneySQL -funktiot.
 */
public interface PersonRepository extends JpaRepository<Person, Long> {

    // --- /naive: N+1-ongelma ---
    // Haetaan vain henkilöt (1 kysely). Jokainen osoite on laiska proxy.
    // Kun templaatti lukee person.address.street, Hibernate ajaa jokaiselle
    // VIELÄ HAKEMATTOMALLE osoitteelle oman SELECTin (N kyselyä).
    @Query("SELECT p FROM Person p")
    List<Person> findAllLazily();

    // --- /: Eager loading, @EntityGraph ---
    // Sama ratkaisu kuin alkuperäisessä esimerkissä. EntityGraph kertoo,
    // että address haetaan heti samassa kyselyssä (LEFT OUTER JOIN).
    // Tulos: 1 kysely.
    @Override
    @EntityGraph(attributePaths = {"address"})
    List<Person> findAll();
}
