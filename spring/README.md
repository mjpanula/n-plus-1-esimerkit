# Names and addresses: Spring Boot 4 + JPA/Hibernate

Kurssin esimerkki `SpringJpaExample` päivitettynä nykyiseen Spring Bootiin.
Tämä on vertailukohta muille versioille (`../go`, `../python`, `../express`,
`../clojure`). Yleiskuvaus ja vertailutaulukot: [`../README.md`](../README.md).

## Käynnistys

```bash
docker compose up --build
```

Avaa <http://localhost:8081>, tunnus **hei / maailma**.

Ilman Dockeria (vaatii Java 25:n ja Mavenin):

```bash
mvn spring-boot:run
```

## Tiedostot

| Tiedosto | Tehtävä |
|----------|---------|
| `pom.xml` | riippuvuudet (dependencies) ja käännös (build) |
| `src/main/resources/application.properties` | konfiguraatio: tietokanta, SQL-loki, OSIV |
| `src/main/resources/db/schema.sql`, `data.sql` | taulut ja testidata, ajetaan käynnistyksessä |
| `NamesAndAddressesApplication.java` | käynnistyspiste (entry point) |
| `Person.java`, `Address.java` | entiteetit (entities), `@ManyToOne` / `@OneToMany` |
| `PersonRepository.java` | `/naive` (`findAllLazily`) ja `/` (`@EntityGraph`) |
| `PersonService.java` | `/sql` (`JOIN FETCH`) ja `/batch` (`setFetchBatchSize`) |
| `PersonController.java` | reitit (routes) |
| `CountService.java` | käyntilaskuri `HttpSession`issa |
| `SecurityConfiguration.java` | kirjautuminen (Spring Security) |
| `QueryCounter.java` | laskee SQL-kyselyt (Hibernaten `StatementInspector` + `ThreadLocal`) |
| `QueryStats.java` | antaa laskurin arvon templaatille renderöinnin aikana |
| `WebConfiguration.java` | nollaa laskurin jokaisen pyynnön alussa (`HandlerInterceptor`) |
| `templates/index.html` | Thymeleaf-näkymä |
| `Dockerfile` | monivaiheinen käännös (multi-stage build): Maven → JRE |

## Neljä hakustrategiaa

```java
// /naive: 1 + 200 kyselyä (laiska lataus templaatissa)
@Query("SELECT p FROM Person p")
List<Person> findAllLazily();

// /: 1 kysely (LEFT OUTER JOIN)
@Override
@EntityGraph(attributePaths = {"address"})
List<Person> findAll();

// /sql: 1 kysely (INNER JOIN)
entityManager.createQuery("SELECT p FROM Person p JOIN FETCH p.address", Person.class)

// /batch: 1 + 2 kyselyä (WHERE id IN (?, ?, ... 100 kpl))
entityManager.unwrap(Session.class).setFetchBatchSize(100);
entityManager.createQuery("SELECT p FROM Person p", Person.class)
```

### Missä N+1-kyselyt tapahtuvat?

`/naive`-reitillä kontrolleri palauttaa listan, jossa jokaisen henkilön
`address` on Hibernaten **proxy** (välittäjäolio). Se on `Address`-luokan
aliluokka, jossa on vain id. Kysely tapahtuu vasta, kun Thymeleaf
renderöi rivin `${person.address.street}` ja kutsuu proxyn metodia
`getStreet()`.

Tämä on mahdollista, koska **Open Session In View** (`spring.jpa.open-in-view=true`)
pitää EntityManagerin auki koko pyynnön ajan. Siksi kyselylaskurikin
(`QueryStats`) luetaan vasta templaatin lopussa: kontrollerin näkökulmasta
kyselyitä on tehty vasta yksi.

`/batch` toimii samoin, mutta kun ensimmäinen proxy alustetaan, Hibernate
alustaa samalla jopa 99 muuta proxya samalla kyselyllä.

## Muutokset alkuperäiseen SpringJpaExampleen

| Alkuperäinen | Tämä versio | Miksi |
|--------------|-------------|-------|
| Spring Boot 2.1, Java 8/11 | Spring Boot 4.2, Java 25 | ajantasaiset versiot |
| `javax.persistence.*` | `jakarta.persistence.*` | Jakarta EE (Spring Boot 3+) |
| `WebSecurityConfigurerAdapter` | `SecurityFilterChain`-bean | vanha tapa poistettiin Spring Security 6:ssa |
| `User.withDefaultPasswordEncoder()` | `BCryptPasswordEncoder` | vanha tapa on vanhentunut (deprecated) |
| H2-tietokanta | SQLite | sama tietokanta kaikissa viidessä versiossa |
| `@ManyToOne` (oletus EAGER) | `@ManyToOne(fetch = LAZY)` | hakustrategia valitaan kyselykohtaisesti |
| `@Autowired`-kentät | konstruktori-injektio | suositeltu tapa, helpompi testata |
| Lombok | tavalliset getterit | vähemmän "taikaa", helpompi vertailla |
| `/` ja `/sql` | lisäksi `/naive` ja `/batch` | ongelma ja kaikki ratkaisut näkyvät rinnakkain |
| – | `QueryCounter` | kyselyiden määrä näkyy sivulla |

Spring Security 7:n oletuskirjautumissivu ja CSRF-suojaus ovat käytössä.
Uloskirjautumislomakkeen `th:action="@{/logout}"` lisää CSRF-tunnisteen
(token) lomakkeeseen automaattisesti.

## Kokeile

- Vaihda `application.properties`issa `spring.jpa.open-in-view=false`.
  Mitkä sivut lakkaavat toimimaan ja miksi? (`LazyInitializationException`)
- Kommentoi `PersonRepository`n `@EntityGraph` pois. Montako kyselyä `/` tekee?
- Lisää `application.properties`iin
  `spring.jpa.properties.hibernate.default_batch_fetch_size=50`.
  Mitä tapahtuu `/naive`-sivulle?
