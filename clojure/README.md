# Names and addresses: Clojure (Ring + next.jdbc + HoneySQL)

Sama sovellus kuin `../spring`, toteutettuna Clojurella.
Yleiskuvaus ja vertailutaulukot: [`../README.md`](../README.md).

Clojure on funktionaalinen Lisp-kieli, joka toimii JVM:llä, eli samalla
virtuaalikoneella kuin Java ja Spring. Clojuresta voi kutsua mitä tahansa
Java-kirjastoa. Tässäkin käytetään samaa SQLite-JDBC-ajuria ja samaa
Jetty-palvelinta kuin Java-maailmassa.

- **Ring**: HTTP-abstraktio (vrt. Servlet API). Web-sovellus on **funktio**,
  joka ottaa pyynnön (map) ja palauttaa vastauksen (map).
- **Reitit**: reititin (router). Reitit ovat dataa (vektoreita).
- **ring-defaults**: valmis middleware-kokoelma: istunnot, CSRF-suojaus,
  lomakeparametrit, staattiset tiedostot.
- **next.jdbc**: ohut kerros JDBC:n päällä. **Ei ORM:ää.**
- **HoneySQL**: SQL-kyselyt Clojure-tietorakenteina (query builder).
- **Hiccup**: HTML Clojure-vektoreina (vrt. Thymeleaf).
- **buddy-hashers**: salasanatiivisteet (bcrypt).

## Käynnistys

```bash
docker compose up --build
```

Avaa <http://localhost:8085>, tunnus **hei / maailma**. Käynnistys kestää
noin 10 sekuntia, koska lähdekoodi käännetään käynnistyksen yhteydessä.

Ilman Dockeria ([Clojure CLI](https://clojure.org/guides/install_clojure)):

```bash
clojure -M -m names-and-addresses.core
```

Clojure-kehityksessä sovellusta ei yleensä käynnistetä uudelleen
muutosten jälkeen. Kehittäjä yhdistää editorin käynnissä olevaan
sovellukseen (**REPL**) ja päivittää funktioita lennosta.

## Tiedostot

| Tiedosto | Tehtävä | Spring-vastine |
|----------|---------|----------------|
| `deps.edn` | riippuvuudet | `pom.xml` |
| `src/names_and_addresses/core.clj` | reitit, middleware-ketju, `-main` | `PersonController`, `@SpringBootApplication` |
| `src/names_and_addresses/db.clj` | DataSource, kyselylaskuri, tietokannan alustus | `application.properties`, `QueryCounter` |
| `src/names_and_addresses/repository.clj` | neljä hakustrategiaa | `PersonRepository`, `PersonService` |
| `src/names_and_addresses/auth.clj` | kirjautuminen ja kirjautumisvaatimus | `SecurityConfiguration` |
| `src/names_and_addresses/views.clj` | Hiccup-näkymät | `templates/index.html` |
| `resources/db/*.sql` | taulut ja testidata | `db/schema.sql`, `data.sql` |

Nimiavaruus (namespace) `names-and-addresses.core` on tiedostossa
`names_and_addresses/core.clj`: viivat muuttuvat tiedostonimessä alaviivoiksi.

Entiteettiluokkia ei ole. Tietokannan rivi on tavallinen map:

```clojure
{:id 1, :first-name "Drona", :last-name "La Grange", :address-id 1}
```

## Neljä hakustrategiaa (`repository.clj`)

```clojure
;; /naive: 1 + 1000 kyselyä (kysely jokaiselle henkilölle mapv:ssä)
(let [persons (jdbc/execute! db ["SELECT * FROM person"])]
  (mapv (fn [p] (assoc p :address (jdbc/execute-one! db ["SELECT * FROM address WHERE id = ?"
                                                         (:address-id p)])))
        persons))

;; /: 1 kysely, JOIN HoneySQL:llä
(sql/format {:select    [:p.first-name :p.last-name :a.street]
             :from      [[:person :p]]
             :left-join [[:address :a] [:= :a.id :p.address-id]]})
;; => ["SELECT p.first_name, p.last_name, a.street FROM person AS p
;;      LEFT JOIN address AS a ON a.id = p.address_id"]

;; /sql: 1 kysely, SQL-merkkijono
(jdbc/execute! db ["SELECT p.first_name, p.last_name, a.street FROM person p JOIN address a ..."])

;; /batch: 2 kyselyä, erähaku käsin
(sql/format {:select [:*] :from [:address] :where [:in :id ids]})
```

## Huomioita

**Ei ORM:ää, ei laiskaa latausta.** Clojure-yhteisö välttää ORM-kirjastoja.
Data on muuttumattomia (immutable) mappeja, ja SQL on näkyvissä. Koska
`(:address person)` on vain mapin avaimen haku, se ei voi ajaa kyselyä.
N+1 syntyy, kun jokaiselle riville haetaan lisätietoja `map`- tai
`for`-rakenteessa. (Jos ORM-tyylistä hakua tarvitaan, on esim. Toucan2,
jonka `hydrate` tekee automaattisesti erähaun.)

**Kyselyt ovat dataa.** HoneySQL-kysely on tavallinen map, jota voi
käsitellä tavallisilla funktioilla ennen SQL:ksi muuntamista:

```clojure
(-> base-query
    (assoc :where [:= :a.street "06 Dennis Pass"])
    (assoc :order-by [:p.last-name])
    sql/format)
```

Tämä on turvallisempaa kuin merkkijonojen yhdistely, koska arvot välitetään
aina parametreina (`?`), mikä estää SQL-injektion (SQL injection).

**Kebab-case.** Clojuressa nimet kirjoitetaan `kebab-case`-muodossa, SQL:ssä
`snake_case`-muodossa. HoneySQL muuntaa `:first-name` → `first_name`, ja
`as-unqualified-kebab-maps` muuntaa tulosrivit takaisin.

**Pyyntökohtainen kyselylaskuri: dynaaminen muuttuja.**
`(def ^:dynamic *query-log* nil)` ja `(binding [*query-log* (atom [])] ...)`
antavat muuttujalle **säiekohtaisen arvon** (thread-local binding).
Clojuressa tämä on `ThreadLocal`in vastine. Jetty käsittelee pyynnön yhdessä
säikeessä, joten arvo pysyy samana koko pyynnön ajan. `next.jdbc/with-logging`
kutsuu lokitusfunktiota jokaiselle SQL-lauseelle.

**Istunto on dataa.** Ringissä istuntoa ei muuteta paikallaan, kuten
`session.setAttribute(...)` Javassa. Käsittelijä lukee istunnon pyynnöstä
(`(:session request)`) ja palauttaa **uuden** istunnon vastauksessa:

```clojure
{:status 200, :body "...", :session (assoc session :count visits)}
```

`{:session nil}` poistaa istunnon, ja `:recreate true` -metadata vaihtaa
istuntotunnisteen kirjautuessa (session fixation protection).

**Middleware on funktio funktiosta.** `(defn wrap-x [handler] (fn [request] ...))`
ottaa käsittelijän ja palauttaa uuden. Ketju kootaan `->`-makrolla
(threading macro) `core.clj`:ssä.

**CSRF-suojaus.** `ring-defaults`in `site-defaults` sisältää
`ring-anti-forgery`n, joka hylkää POST-pyynnön ilman oikeaa tunnistetta
(token), kuten Spring Security. Lomakkeisiin lisätään piilokenttä
(`csrf-field` `views.clj`:ssä).
