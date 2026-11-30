# N+1-kyselyongelma viidellä palvelinalustalla

Kurssilla olemme tehneet palvelinohjelmointia Spring Bootilla. Tässä kansiossa
sama sovellus on toteutettu viidellä eri alustalla:

| Kansio      | Kieli / alusta | Web-kehys (web framework)  | Tietokantakerros           | Portti |
|-------------|----------------|----------------------------|----------------------------|--------|
| `spring/`   | Java           | Spring Boot 4 (Spring MVC) | Spring Data JPA, Hibernate | 8081   |
| `go/`       | Go             | `net/http` (standardikirjasto) | GORM                   | 8082   |
| `python/`   | Python         | FastAPI                    | SQLAlchemy 2               | 8083   |
| `express/`  | JavaScript (Node.js) | Express.js 5         | Sequelize                  | 8084   |
| `clojure/`  | Clojure (JVM)  | Ring + Reitit              | next.jdbc + HoneySQL (ei ORM:ää) | 8085   |

Esimerkkien tarkoitus on näyttää, että Springin kanssa opitut asiat ovat
**yleisiä palvelinohjelmoinnin käsitteitä**. Syntaksi ja kirjastot vaihtelevat,
mutta jokaisessa ekosysteemissä on samat osat:

- reititys (routing): URL-osoite ohjataan oikealle funktiolle
- välikerrokset (middleware): pyyntö kulkee kerrosten läpi ennen käsittelijää
- tietokantakerros (ORM tai kyselykirjasto) ja kyselyjen tehokkuus
- istunnot (sessions) ja kirjautuminen (authentication)
- palvelimella renderöidyt näkymät (server-side rendering, templates)
- kontitus (containerization) Dockerilla

Pohjana on kurssin esimerkki `../SpringJpaExample` ([MOOC Web-palvelinohjelmointi,
osa 3: N+1-kyselyn ongelma](https://web-palvelinohjelmointi-21.mooc.fi/osa-3/3-n-plus-1-kyselyn-ongelma)).
`spring/`-kansiossa on sama esimerkki päivitettynä Spring Boot 4:ään, ja
mukana on samat lisäykset kuin muissa versioissa.

---

## Pikakäynnistys (quick start)

Kaikki viisi kerralla (ensimmäinen käännös kestää useita minuutteja):

```bash
docker compose up --build
```

Yksi kerrallaan:

```bash
docker compose up --build python     # tai: cd python && docker compose up --build
```

Podmanilla komennot ovat samat: `podman compose up --build`.

Avaa selaimessa esim. <http://localhost:8083> ja kirjaudu tunnuksella
**hei / maailma**. Pysäytys: `Ctrl+C` ja `docker compose down`.

---

## Sovellus

Tietokannassa on 200 osoitetta (`address`) ja 1000 henkilöä (`person`).
Jokainen henkilö asuu yhdessä osoitteessa, ja samassa osoitteessa asuu
keskimäärin viisi henkilöä.

```
address (id, street)          person (id, first_name, last_name, address_id)
   1 ────────────────────────<  monta
```

JPA:n termein `Person` → `Address` on **@ManyToOne**-suhde ja
`Address` → `Person` on **@OneToMany**-suhde.

Jokaisessa versiossa on samat sivut. Kaikki listasivut näyttävät **saman
listan** (henkilön nimi ja katuosoite), mutta data haetaan eri
hakustrategialla (fetch strategy):

| Polku    | Strategia                                  | Kyselyitä |
|----------|--------------------------------------------|-----------|
| `/naive` | naiivi haku: **N+1-ongelma**               | 1 + N     |
| `/`      | eager loading JOINilla (ORM:n keinoin)     | 1         |
| `/sql`   | itse kirjoitettu JOIN-kysely               | 1         |
| `/batch` | erähaku (batch fetching), `WHERE id IN (...)` | 2–3    |
| `/login` | kirjautumislomake (GET) ja kirjautuminen (POST) | –    |
| `/logout`| uloskirjautuminen (POST)                   | –         |

Lisäksi jokainen sivu näyttää:

- **montako SQL-kyselyä** sivun lataus vaati (keltainen laatikko ja
  ensimmäiset kyselyt avattavana listana)
- **käyntilaskurin**, joka on tallennettu istuntoon (session), kuten
  alkuperäisen esimerkin `CountService`

Jokainen sovellus myös tulostaa kaikki SQL-lauseet konsoliin
(vrt. `spring.jpa.show-sql=true`). Tulostuksen saa pois ympäristömuuttujalla
`SHOW_SQL=false` (ei Springissä).

---

## Mikä on N+1-ongelma?

Halutaan näyttää lista henkilöistä osoitteineen. Naiivi toteutus:

```
SELECT * FROM person;                      -- 1 kysely, palauttaa N = 1000 riviä
SELECT * FROM address WHERE id = 1;        -- \
SELECT * FROM address WHERE id = 2;        --  |  N kyselyä:
SELECT * FROM address WHERE id = 3;        --  |  yksi jokaista henkilöä kohden
...                                        -- /
```

Yhteensä **1 + N** kyselyä. Nimi tulee tästä, ja usein se kirjoitetaan
"N+1". Sama tieto saadaan yhdellä kyselyllä:

```sql
SELECT p.first_name, p.last_name, a.street
FROM person p JOIN address a ON a.id = p.address_id;
```

### Miksi se on ongelma?

Jokainen kysely on **edestakainen matka (round trip)** sovelluksen ja
tietokannan välillä. Tässä esimerkissä SQLite on samassa prosessissa, joten
matka on lyhyt, eikä ero välttämättä tunnu. Oikeassa järjestelmässä tietokanta
on toisella koneella:

| Kyselyitä | Verkkoviive 0,5 ms / kysely | 5 ms (eri datakeskus) |
|-----------|-----------------------------|-----------------------|
| 1         | 0,5 ms                      | 5 ms                  |
| 1001      | ~0,5 s                      | ~5 s                  |

Kyselyiden määrä kasvaa lineaarisesti datan mukana. Kehitysvaiheessa
10 rivillä kaikki toimii nopeasti, mutta tuotannossa 10 000 rivillä sivu
hidastuu tai kaatuu. Lisäksi jokainen kysely kuormittaa tietokantaa ja
varaa yhteyspoolin (connection pool) yhteyden.

### Miten N+1 syntyy?

1. **Laiska lataus (lazy loading)** ORM-kirjastoissa (JPA/Hibernate,
   SQLAlchemy). Kenttä `person.address` näyttää tavalliselta kentältä, mutta
   sen lukeminen ajaa kyselyn huomaamatta. Tämä on salakavalin muoto, koska
   koodissa ei näy yhtään kyselyä. Springissä kysely tapahtuu jopa vasta
   **Thymeleaf-templaatissa** (ks. Open Session In View alla).
2. **Kysely silmukassa (query in a loop)**. Yleisin muoto kielissä, joissa
   ORM ei lataa laiskasti (Go, Node.js, Clojure):
   ```js
   for (const person of persons) {
     person.address = await person.getAddress();   // kysely joka kierroksella
   }
   ```
3. **GraphQL-resolverit** ja muut rakenteet, joissa jokainen kenttä haetaan
   erikseen (ks. kurssin GraphQL-materiaali ja DataLoader).

### Miten N+1 huomataan?

- Laita SQL-loki päälle kehityksen aikana ja katso, mitä tapahtuu yhden
  sivulatauksen aikana. Jos sama kysely toistuu eri id:llä, kyseessä on N+1.
- Laske kyselyt, kuten nämä esimerkit tekevät. Testeissä voi tarkistaa, että
  sivu tekee enintään *k* kyselyä.
- Tuotannossa N+1 näkyy APM-työkaluissa (Application Performance Monitoring)
  ja hitaiden kyselyjen lokeissa.

---

## Ratkaisut: neljä hakustrategiaa

### 1. Eager loading JOINilla (`/`)

ORM:lle kerrotaan **kyselykohtaisesti**, että liittyvä olio haetaan heti
samassa kyselyssä `LEFT OUTER JOIN`illa.

| Alusta     | Koodi |
|------------|-------|
| Spring     | `@EntityGraph(attributePaths = {"address"}) List<Person> findAll();` |
| Python     | `select(Person).options(joinedload(Person.address))` |
| Go (GORM)  | `db.Joins("Address").Find(&persons)` |
| Express    | `Person.findAll({ include: { model: Address, as: 'address' } })` |
| Clojure    | HoneySQL: `{:select [...] :from [[:person :p]] :left-join [[:address :a] [:= :a.id :p.address-id]]}` |

### 2. Itse kirjoitettu JOIN (`/sql`)

Kehittäjä kirjoittaa kyselyn itse. Springissä kysely on JPQL:ää
(`SELECT p FROM Person p JOIN FETCH p.address`). Muissa versioissa se on
tavallista SQL:ää. Tulos on litteitä rivejä (flat rows), jotka muutetaan
templaatin tarvitsemaan muotoon. Itse kirjoitettu SQL on myös ainoa keino
optimoida kysely täysin, esim. hakemalla vain tarvittavat sarakkeet.

### 3. Erähaku (batch fetching) (`/batch`)

Haetaan ensin henkilöt, kerätään niiden viiteavaimet (foreign keys) ja haetaan
kaikki osoitteet **yhdellä** kyselyllä:

```sql
SELECT * FROM person;
SELECT * FROM address WHERE id IN (1, 2, 3, ..., 200);
```

| Alusta     | Koodi |
|------------|-------|
| Spring     | `session.setFetchBatchSize(100)` / `@BatchSize(size = 100)` / `hibernate.default_batch_fetch_size` |
| Python     | `select(Person).options(selectinload(Person.address))` |
| Go (GORM)  | `db.Preload("Address").Find(&persons)` |
| Express    | käsin: `Address.findAll({ where: { id: { [Op.in]: ids } } })` |
| Clojure    | käsin: HoneySQL `{:where [:in :id ids]}` |

**JOIN vai IN?** Many-to-one-suhteessa (henkilö → osoite) JOIN on yleensä
paras. One-to-many-suhteessa (osoite → henkilöt) JOIN **monistaa** "yksi"-puolen
rivit: jos osoitteessa asuu viisi henkilöä, osoitteen tiedot tulevat viidesti.
Jos JOINeja on useampi, rivimäärä voi kasvaa räjähdysmäisesti
(karteesinen tulo, cartesian product). Erähaku ei monista rivejä. Siksi
esimerkiksi SQLAlchemyn dokumentaatio suosittelee `selectinload`ia kokoelmille.

### 4. Ei kannata: EAGER kaikkialle

JPA:ssa suhteen voi merkitä `@ManyToOne(fetch = FetchType.EAGER)`.
Se ei ratkaise N+1-ongelmaa: jos kysely ei tee JOINia, Hibernate hakee
EAGER-suhteet **heti perään** erillisillä kyselyillä, eli N+1 tapahtuu silti.
Lisäksi data haetaan aina, myös silloin kun sitä ei tarvita.
Alkuperäisessä SpringJpaExamplessa oli JPA:n oletus (`@ManyToOne` = EAGER).
Tässä versiossa suhde on vaihdettu LAZYksi, ja hakustrategia valitaan
kyselykohtaisesti. Se on yleinen suositus.

---

## Mitatut tulokset

Kyselyiden määrä yhdellä sivulatauksella (1000 henkilöä, 200 eri osoitetta):

|             | `/naive` | `/` | `/sql` | `/batch` |
|-------------|---------:|----:|-------:|---------:|
| Spring      | **201**  | 1   | 1      | 3        |
| Python      | **201**  | 1   | 1      | 2        |
| Go          | **1001** | 1   | 1      | 2        |
| Express     | **1001** | 1   | 1      | 2        |
| Clojure     | **1001** | 1   | 1      | 2        |

### Miksi Springissä ja Pythonissa 201 eikä 1001?

Hibernatessa ja SQLAlchemyssä on **identity map** -suunnittelumalli
(identity map pattern). JPA:ssa sitä kutsutaan nimellä **persistence context**
tai "first-level cache". Se on pyyntökohtainen muisti, joka pitää kirjaa jo
ladatuista olioista id:n perusteella. Kun toinen henkilö viittaa jo
haettuun osoitteeseen, kyselyä ei tehdä uudelleen. Kyselyitä on siis
1 + *eri osoitteiden määrä* = 1 + 200.

GORM, Sequelize ja next.jdbc eivät pidä tällaista muistia, joten jokainen
`getAddress()`-kutsu menee tietokantaan asti.

Identity map lieventää ongelmaa, mutta ei poista sitä: jos jokainen
henkilö asuisi eri osoitteessa, kyselyitä olisi silti 1001.

Springin `/batch` tekee 3 kyselyä, koska erän koko on 100: 200 osoitetta
vaatii kaksi erää. Muissa versioissa kaikki id:t ovat yhdessä IN-listassa.

---

## Käsitteiden vastaavuudet

Sama asia eri ekosysteemeissä. **Lihavoitu** = tässä esimerkissä käytetty.

| Käsite | Spring | Go | Python | Express (Node.js) | Clojure |
|--------|--------|----|--------|-------------------|---------|
| Riippuvuuksien hallinta (dependency management) | **Maven** `pom.xml` (tai Gradle) | **Go modules** `go.mod`, `go.sum` | **pip** `requirements.txt` (tai uv, Poetry) | **npm** `package.json`, `package-lock.json` | **tools.deps** `deps.edn` (tai Leiningen) |
| Web-kehys | **Spring MVC** | **net/http** (tai Gin, Echo, Chi) | **FastAPI** (tai Flask, Django) | **Express** (tai Fastify, NestJS) | **Ring + Reitit** (tai Compojure) |
| HTTP-palvelin | upotettu **Tomcat** | sisäänrakennettu | **Uvicorn** (ASGI) | sisäänrakennettu `http` | **Jetty** |
| Reitti (route) | `@GetMapping("/")` | `mux.HandleFunc("GET /", h)` | `@app.get("/")` | `app.get('/', h)` | `["/" {:get h}]` |
| Välikerros (middleware) | `Filter`, **`HandlerInterceptor`** | `func(http.Handler) http.Handler` | **`@app.middleware("http")`** | **`app.use(fn)`** | **`(defn wrap-x [handler] ...)`** |
| Riippuvuuksien injektointi (DI) | **`@Autowired`**, konstruktori-injektio | käsin: struct-kentät | **`Depends(...)`** | käsin: import / parametrit | käsin: funktion parametrit |
| ORM / tietokanta | **JPA + Hibernate** | **GORM** (tai sqlx, sqlc, ent) | **SQLAlchemy** (tai Django ORM) | **Sequelize** (tai Prisma, Knex, TypeORM, Drizzle) | **next.jdbc + HoneySQL** (tai Toucan2) |
| Entiteetti (entity) | `@Entity class Person` | `type Person struct` | `class Person(Base)` | `sequelize.define('Person', ...)` | tavallinen map `{:id 1 ...}` |
| Laiska lataus (lazy loading) | `FetchType.LAZY` + proxy | ei ole | `relationship()` (oletus `lazy="select"`) | `await person.getAddress()` (eksplisiittinen) | ei ole |
| Eager loading (JOIN) | `@EntityGraph`, `JOIN FETCH` | `Joins("Address")` | `joinedload()` | `include` | itse: JOIN-kysely |
| Erähaku (batch) | `@BatchSize` | `Preload("Address")` | `selectinload()` | itse (tai DataLoader) | itse |
| Identity map | persistence context | – | Session | – | – |
| SQL-loki | `spring.jpa.show-sql` | GORM Logger | `create_engine(echo=True)` | `logging:`-asetus | `jdbc/with-logging` |
| Pyyntökohtainen muuttuja | **`ThreadLocal`** | **`context.Context`** | **`ContextVar`** | **`AsyncLocalStorage`** | **`^:dynamic` + `binding`** |
| Istunto (session) | `HttpSession` (palvelin) | **scs** (palvelin) | **SessionMiddleware** (eväste!) | **express-session** (palvelin) | **ring session** (palvelin) |
| Kirjautuminen | **Spring Security** | itse (+ bcrypt) | itse (+ bcrypt) | itse (+ bcryptjs) (tai Passport.js) | itse (+ buddy) |
| CSRF-suojaus | automaattinen | **`http.CrossOriginProtection`** | ei (SameSite-eväste) | ei (SameSite-eväste) | **ring-defaults (anti-forgery)** |
| Näkymät (templates) | **Thymeleaf** | **html/template** | **Jinja2** | **EJS** (tai Pug, Handlebars) | **Hiccup** (tai Selmer) |
| Kontin pohjaimage | `eclipse-temurin` (JRE) | `alpine` (staattinen binääri) | `python:slim` | `node:slim` | `clojure` (JDK + tools.deps) |

### Huomioita eroista

- **Spring tekee paljon automaattisesti**, muissa kirjoitetaan itse.
  Esimerkiksi kirjautumislomake, istuntotunnisteen vaihto kirjautuessa
  (session fixation protection) ja CSRF-suojaus tulevat Spring Securityn
  mukana. Muissa ne rakennetaan itse tai erillisillä kirjastoilla. Valmiit
  ratkaisut ovat turvallisempia ja nopeampia, mutta piilottavat toimintaa.
  Itse rakentaminen opettaa, mitä konepellin alla tapahtuu.

- **Riippuvuuksien injektointi (DI)**: Springissä säiliö (IoC container) luo
  oliot ja kytkee ne yhteen. Go:ssa, Nodessa ja Clojuressa kytkentä tehdään
  käsin `main`-funktiossa tai moduulien importeilla. FastAPI:n `Depends()` on
  kevyt DI-mekanismi. Taustalla on sama periaate: komponentti ei luo
  riippuvuuksiaan itse, vaan saa ne ulkopuolelta.

- **Säiemalli (threading model)** vaikuttaa siihen, miten pyyntökohtainen
  data tallennetaan. Spring (Servlet) käsittelee jokaisen pyynnön omassa
  säikeessään (thread-per-request), joten `ThreadLocal` riittää. Node.js:ssä
  on yksi säie ja tapahtumasilmukka (event loop), joten tarvitaan
  `AsyncLocalStorage`. Pythonin `ContextVar` toimii sekä säikeissä että
  async-koodissa. Go välittää `context.Context`-arvon eksplisiittisesti
  funktiolta toiselle.

- **Istunnon tallennuspaikka**: Springin `HttpSession`, scs,
  express-session ja Ringin session pitävät datan **palvelimen muistissa**,
  ja evästeessä on vain tunniste. FastAPI:n (Starletten) `SessionMiddleware`
  tallentaa koko datan **allekirjoitettuun evästeeseen** (signed cookie).
  Silloin palvelin on tilaton (stateless) ja skaalautuu helposti, mutta
  evästeeseen ei saa laittaa salaisuuksia eikä paljon dataa. Muistissa
  olevat istunnot katoavat, kun palvelin käynnistetään uudelleen, eivätkä ne
  toimi usean palvelininstanssin kanssa. Tuotannossa käytetään esim.
  Redistä tai tietokantaa.

- **Open Session In View (OSIV)**: Springissä `spring.jpa.open-in-view=true`
  on oletus. Silloin EntityManager on auki koko pyynnön ajan, myös
  Thymeleaf-renderöinnin aikana. Siksi laiska lataus "toimii" templaatissa,
  ja siksi N+1-kyselyt syntyvät näkymässä, jossa niitä ei osaa epäillä.
  Moni pitää OSIVia antipatternina (anti-pattern) ja kytkee sen pois. Silloin
  laiska lataus templaatissa kaatuu `LazyInitializationException`iin, mikä
  pakottaa hakemaan tarvittavan datan palvelukerroksessa. Pythonin versio
  toimii samoin: Session on auki templaatin renderöinnin ajan.

- **ORM vai ei?** Clojure-yhteisö välttää yleensä ORM:ää. Data on
  tavallisia mappeja, ja SQL kirjoitetaan itse tai rakennetaan
  datarakenteista (HoneySQL). Go-yhteisössä moni suosii samasta syystä
  kevyitä kirjastoja (sqlx, sqlc). Ilman ORM:ää laiskaa latausta ei ole,
  joten N+1 ei synny "vahingossa". Se syntyy silti silmukasta, jos
  kehittäjä ei ajattele kyselyiden määrää.

---

## Kansiorakenne

```
n-plus-1-esimerkit/
├── README.md          ← tämä tiedosto
├── compose.yaml       ← kaikki viisi sovellusta kerralla
├── yhteiset/          ← tietokannan rakenne, testidata ja CSS (alkuperäiset)
├── spring/            ← Spring Boot 4 (vertailukohta)
├── go/
├── python/
├── express/
└── clojure/
```

Jokainen projekti on itsenäinen, ja sillä on oma `README.md`, `Dockerfile` ja
`compose.yaml`. Tiedostot `schema.sql`, `data.sql` ja `style.css` on
kopioitu jokaiseen projektiin, koska Docker-käännös näkee vain oman
kansionsa (build context). Muokkaa ensin `yhteiset/`-kansion tiedostoa ja
kopioi se sitten projekteihin.

---

## Tehtäviä

1. **Vertaa lokeja.** Käynnistä kaksi versiota ja avaa `/naive` molemmissa.
   Seuraa konsolin SQL-lokia (`docker compose logs -f go`). Miltä N+1 näyttää
   lokissa?
2. **Identity map.** Miksi Springin `/naive` tekee 201 kyselyä, mutta Go:n
   1001? Muuta testidataa niin, että jokainen henkilö asuu eri osoitteessa.
   Montako kyselyä Spring tekee nyt?
3. **Open Session In View.** Aseta Spring-versiossa
   `spring.jpa.open-in-view=false`. Mitä `/naive`-sivulle tapahtuu ja miksi?
   Toimivatko muut sivut?
4. **EAGER.** Vaihda Spring-versiossa `@ManyToOne(fetch = FetchType.EAGER)`
   ja avaa `/naive`. Montako kyselyä nyt tehdään, ja missä vaiheessa?
5. **Käänteinen suunta.** Lisää johonkin versioon sivu, joka listaa
   osoitteet ja niissä asuvat henkilöt (one-to-many). Toteuta se ensin
   naiivisti ja sitten JOINilla ja erähaulla. Montako riviä JOIN palauttaa?
6. **Testi kyselyiden määrälle.** Kirjoita testi, joka varmistaa, että
   `/`-sivu tekee täsmälleen yhden kyselyn. Kaikissa versioissa on jo
   kyselylaskuri, jota voi hyödyntää.
7. **Oikea verkkoviive.** Vaihda jonkin version tietokannaksi PostgreSQL
   erillisessä kontissa (lisää palvelu `compose.yaml`:iin). Mittaa
   `/naive`- ja `/`-sivujen latausaika selaimen kehitystyökaluilla.

---

## Vianetsintä

- **`localhost` ei vastaa, mutta `127.0.0.1` vastaa** (Podman): jotkin
  palvelimet (Uvicorn, Node) kuuntelevat kontissa vain IPv4-osoitteessa, ja
  `localhost` voi ohjautua IPv6-osoitteeseen `::1`. Käytä
  osoitetta `http://127.0.0.1:PORTTI`.
- **Portti on jo käytössä**: vaihda `compose.yaml`:ssa vasen puoli, esim.
  `"9083:8083"`.
- **Ensimmäinen käännös on hidas**: Maven, npm, pip, Go ja Clojure lataavat
  riippuvuudet. Seuraavat käännökset käyttävät välimuistia (layer cache), koska
  riippuvuudet asennetaan Dockerfilessä ennen lähdekoodin kopiointia.
- **Clojure-versio käynnistyy hitaasti** (~10 s): lähdekoodi käännetään
  käynnistyksessä. Odota, kunnes lokissa lukee `Started`.
- **Tietokanta nollautuu** joka käynnistyksessä, koska `schema.sql` pudottaa
  taulut ja luo ne uudelleen (vrt. `ddl-auto=create-drop`).
