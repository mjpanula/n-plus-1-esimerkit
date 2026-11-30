# Names and addresses: Express.js + Sequelize

Sama sovellus kuin `../spring`, toteutettuna Node.js:llä.
Yleiskuvaus ja vertailutaulukot: [`../README.md`](../README.md).

- **Express 5**: Node.js:n tunnetuin web-kehys. Minimalistinen: lähes kaikki
  toiminnallisuus tulee middlewareista.
- **Sequelize 6**: vakiintunut ORM (vrt. JPA). Muita suosittuja ovat
  Prisma, TypeORM, Drizzle ja kyselynrakentaja Knex.
- **express-session**: palvelinpuolen istunnot, kuten `HttpSession`.
- **EJS** (Embedded JavaScript): templaatit, joissa on tavallista
  JavaScriptiä (vrt. Thymeleaf).

## Käynnistys

```bash
docker compose up --build
```

Avaa <http://localhost:8084> (tai <http://127.0.0.1:8084>), tunnus **hei / maailma**.

Ilman Dockeria (Node.js 24+):

```bash
npm install
npm start
```

`sqlite3` on natiivimoduuli (C++), jonka asennusskripti lataa valmiin
binäärin. npm 11 ei aja asennusskriptejä ilman lupaa, joten lupa on annettu
`package.json`in `allowScripts`-kentässä (`npm approve-scripts sqlite3`).

## Tiedostot

| Tiedosto | Tehtävä | Spring-vastine |
|----------|---------|----------------|
| `package.json`, `package-lock.json` | riippuvuudet ja lukitut versiot | `pom.xml` |
| `src/app.js` | sovellus, middleware-ketju, reitit, käynnistys | `PersonController`, `@SpringBootApplication` |
| `src/db.js` | Sequelize-yhteys, kyselylaskuri, tietokannan alustus | `application.properties`, `QueryCounter` |
| `src/models.js` | mallit ja suhteet (associations) | `Person.java`, `Address.java` |
| `src/repository.js` | neljä hakustrategiaa | `PersonRepository`, `PersonService` |
| `src/auth.js` | käyttäjä, salasanan tarkistus, kirjautumisvaatimus | `SecurityConfiguration` |
| `views/*.ejs` | näkymät | `templates/index.html` |

Projekti käyttää ES-moduuleja (`"type": "module"`): `import`/`export`
`require()`:n sijaan.

## Neljä hakustrategiaa (`src/repository.js`)

```js
// /naive: 1 + 1000 kyselyä (await silmukassa)
const persons = await Person.findAll();
for (const person of persons) {
  const address = await person.getAddress();   // kysely joka kierroksella!
}

// /: 1 kysely (LEFT OUTER JOIN), vrt. @EntityGraph
Person.findAll({ include: { model: Address, as: 'address' } });

// /sql: 1 kysely, itse kirjoitettu SQL
sequelize.query('SELECT p.first_name, p.last_name, a.street FROM person p JOIN address a ...',
                { type: QueryTypes.SELECT });

// /batch: 2 kyselyä, erähaku käsin
const ids = [...new Set(persons.map((p) => p.addressId))];
Address.findAll({ where: { id: { [Op.in]: ids } } });
```

## Huomioita

**Laiska lataus on eksplisiittistä.** Sequelize lisää `belongsTo`-suhteesta
`Person`-olioihin metodin `getAddress()`. Se ajaa kyselyn ja palauttaa
`Promise`n. Koska tietokantahaku on Node.js:ssä aina asynkroninen, se ei voi
tapahtua "huomaamatta" kentän lukemisen yhteydessä, kuten Javassa.
Templaatti ei siis voi laukaista kyselyä. N+1 syntyy, kun `getAddress()`ia
kutsutaan silmukassa.

**`await` silmukassa** ajaa kyselyt **peräkkäin**: seuraava alkaa vasta,
kun edellinen on valmis. `Promise.all(persons.map((p) => p.getAddress()))`
ajaisi ne rinnakkain. Silloin sivu latautuisi nopeammin, mutta kyselyitä olisi
yhä 1000, ja tietokanta kuormittuisi entistä enemmän. Rinnakkaistus ei korjaa
N+1-ongelmaa.

**DataLoader.** Erähaku käsin (`/batch`) on juuri se, minkä Facebookin
`dataloader`-kirjasto tekee automaattisesti. Se kerää samassa
tapahtumasilmukan kierroksessa (event loop tick) pyydetyt id:t ja hakee ne
yhdellä kyselyllä. Kirjastoa käytetään erityisesti GraphQL-palvelimissa.

**Pyyntökohtainen kyselylaskuri: `AsyncLocalStorage`.** Node.js käsittelee
kaikki pyynnöt **yhdessä säikeessä** (single-threaded event loop). Siksi
Javan `ThreadLocal` ei toimisi: kaksi samanaikaista pyyntöä jakaisivat saman
säikeen. `AsyncLocalStorage` seuraa asynkronista suoritusketjua
(`await`, callbackit), ja jokaisella pyynnöllä on oma listansa
(`src/db.js` ja middleware `src/app.js`issa).

**Middleware-järjestys.** Expressissä middlewaret ajetaan siinä
järjestyksessä, jossa ne rekisteröidään `app.use()`lla. Reittikohtaisen
middlewaren voi antaa reitin määrittelyssä:
`app.get('/naive', requireLogin, handler)`.

**Istunnot.** `express-session` pitää istunnot oletuksena muistissa
(`MemoryStore`). Se varoittaa käynnistyksessä, ettei MemoryStore sovi
tuotantoon. Tuotannossa käytetään esim. Redistä (`connect-redis`).
`req.session.regenerate()` vaihtaa istuntotunnisteen kirjautuessa (session
fixation protection). Spring Security tekee saman automaattisesti.

**CSRF.** Expressissä ei ole sisäänrakennettua CSRF-suojausta (vanha
`csurf`-kirjasto on vanhentunut). Tässä esimerkissä sitä lieventää
`sameSite: 'lax'`-eväste. Tuotannossa käytetään esim. `csrf-csrf`-kirjastoa.

**Kontti ja signaalit.** Kontissa `node` on prosessi numero 1 (PID 1), joka
ei oletuksena reagoi `SIGTERM`-signaaliin. Siksi `app.js` käsittelee sen
itse, jotta `docker stop` ei joudu odottamaan 10 sekuntia.
