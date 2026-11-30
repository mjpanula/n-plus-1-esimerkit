package namesandaddresses;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.hibernate.Session;
import org.springframework.stereotype.Service;

/**
 * Palvelukerros (service layer). Tässä käytetään suoraan EntityManageria,
 * kuten alkuperäisessä esimerkissä.
 */
@Service
public class PersonService {

    // Pyyntökohtainen EntityManager. Sen sisällä on pysyvyyskonteksti
    // (persistence context, "first-level cache"), joka muistaa jo ladatut
    // entiteetit id:n perusteella.
    @PersistenceContext
    private EntityManager entityManager;

    /**
     * /sql: itse kirjoitettu JPQL-kysely, jossa JOIN FETCH.
     * JOIN FETCH = "liitä ja täytä samalla". Tulos: 1 kysely.
     */
    public List<Person> findAllWithJoinFetch() {
        String jpql = "SELECT p FROM Person p JOIN FETCH p.address";
        return entityManager.createQuery(jpql, Person.class).getResultList();
    }

    /**
     * /batch: erähaku (batch fetching).
     *
     * Henkilöt haetaan ilman JOINia (1 kysely). Hibernatelle kerrotaan, että
     * kun laiska proxy pitää alustaa, se saa samalla alustaa jopa 100 muuta
     * samanlaista proxya yhdellä kyselyllä: SELECT ... WHERE id IN (?, ?, ...).
     * 200 eri osoitetta / 100 = 2 kyselyä. Tulos: 1 + 2 = 3 kyselyä.
     *
     * Asetus koskee vain tämän pyynnön Sessionia (Open Session In View).
     * Koko sovellukselle sama asetetaan application.propertiesissa:
     *   spring.jpa.properties.hibernate.default_batch_fetch_size=100
     * tai entiteettiluokalle annotaatiolla @BatchSize(size = 100).
     *
     * Vastineet: SQLAlchemy selectinload(), GORM Preload(), "DataLoader".
     */
    public List<Person> findAllWithBatchFetching() {
        entityManager.unwrap(Session.class).setFetchBatchSize(100);
        return entityManager.createQuery("SELECT p FROM Person p", Person.class)
                .getResultList();
    }
}
