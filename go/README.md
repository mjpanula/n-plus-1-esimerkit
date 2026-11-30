# Names and addresses: Go (net/http + GORM)

Sama sovellus kuin `../spring`, toteutettuna Go-kielellä.
Yleiskuvaus ja vertailutaulukot: [`../README.md`](../README.md).

- **net/http**: Go:n standardikirjaston HTTP-palvelin ja reititin. Go 1.22:sta
  lähtien reititin tukee HTTP-metodeja (`"GET /naive"`), joten erillistä
  web-kehystä ei tarvita. (Suosittuja kehyksiä ovat silti Gin, Echo ja Chi.)
- **GORM**: Go:n suosituin ORM.
- **scs**: istunnonhallinta (session management), palvelinpuolen istunnot
  kuten `HttpSession`.
- **html/template**: standardikirjaston templaattikieli, joka escapaa HTML:n
  automaattisesti (XSS-suojaus).

## Käynnistys

```bash
docker compose up --build
```

Avaa <http://localhost:8082>, tunnus **hei / maailma**.

Ilman Dockeria (Go 1.25+):

```bash
go run .
```

## Tiedostot

Go-ohjelma on yksi paketti (`package main`), joka on jaettu useaan
tiedostoon. Kaikki tiedostot näkevät toistensa funktiot.

| Tiedosto | Tehtävä | Spring-vastine |
|----------|---------|----------------|
| `go.mod`, `go.sum` | riippuvuudet ja niiden tarkistussummat (checksums) | `pom.xml` |
| `main.go` | käynnistys, tietokanta, reitit, middleware-ketju | `@SpringBootApplication`, `application.properties` |
| `models.go` | GORM-mallit (structit) | `Person.java`, `Address.java` |
| `repository.go` | neljä hakustrategiaa | `PersonRepository`, `PersonService` |
| `handlers.go` | HTTP-käsittelijät (handlers) | `PersonController`, `CountService` |
| `auth.go` | kirjautuminen ja kirjautumisvaatimus (middleware) | `SecurityConfiguration` |
| `querylog.go` | kyselylaskuri (GORM Logger + `context.Context`) | `QueryCounter`, `WebConfiguration` |
| `templates/*.html` | näkymät | `templates/index.html` |

`//go:embed`-direktiivi sisällyttää templaatit, CSS:n ja SQL-tiedostot
**käännettyyn binääriin**. Valmis ohjelma on yksi tiedosto, jolla ei ole
riippuvuuksia. Siksi ajokontti (`alpine`) on vain noin 20 Mt, kun
Java-versiossa se on satoja megatavuja.

## Neljä hakustrategiaa (`repository.go`)

```go
// /naive: 1 + 1000 kyselyä (silmukka)
db.Find(&persons)
for i := range persons {
    db.Take(&address, persons[i].AddressID)   // kysely joka kierroksella!
}

// /: 1 kysely (LEFT JOIN), vrt. @EntityGraph
db.Joins("Address").Find(&persons)

// /sql: 1 kysely, itse kirjoitettu SQL
db.Raw("SELECT p.first_name, p.last_name, a.street FROM person p JOIN address a ...").Scan(&rows)

// /batch: 2 kyselyä (WHERE id IN (...)), vrt. @BatchSize
db.Preload("Address").Find(&persons)
```

## Huomioita

**GORMissa ei ole laiskaa latausta.** Jos kyselyssä ei pyydetä osoitetta
(`Joins` tai `Preload`), `person.Address` on `nil`. Templaatissa
`{{.Address.Street}}` ei siis voi ajaa kyselyä. N+1-ongelma syntyy
Go-koodissa **näkyvästi**: kyselyt tehdään silmukassa. Monen mielestä tämä on
parempi kuin JPA:n "taika", koska koodia lukemalla näkee, missä tietokantaa
käytetään.

**Ei identity mapia.** GORM ei muista jo haettuja olioita, joten sama osoite
haetaan uudelleen jokaiselle henkilölle: 1 + 1000 kyselyä (Springissä 1 + 200).

**Virheenkäsittely.** Go:ssa ei ole poikkeuksia (exceptions). Funktiot
palauttavat virheen viimeisenä paluuarvona, ja kutsuja tarkistaa sen:
`if err != nil { ... }`. Springissä virhe heitetään poikkeuksena, ja kehys
muuttaa sen virhesivuksi.

**`context.Context` pyyntökohtaisena datana.** Go:ssa ei ole `ThreadLocal`ia
(goroutinet eivät ole säikeitä). Pyynnön `Context` välitetään eteenpäin
parametrina: `fetch(r.Context())` → `db.WithContext(ctx)` → GORM Logger.
`withQueryLog`-middleware lisää kontekstiin pyynnön oman kyselylistan.
Samaa kontekstia käytetään myös aikakatkaisuihin (timeouts) ja pyynnön
peruuttamiseen (cancellation).

**Middleware on funktio.** `func(next http.Handler) http.Handler` ottaa
käsittelijän ja palauttaa uuden käsittelijän, joka tekee jotain ennen ja/tai
jälkeen kutsun `next.ServeHTTP(w, r)`. Ketju kootaan `main.go`:ssa.

**CSRF-suojaus.** `http.NewCrossOriginProtection()` (Go 1.25+) hylkää
toiselta sivustolta tulevat POST-pyynnöt selaimen `Sec-Fetch-Site`- ja
`Origin`-otsakkeiden perusteella. Tunnisteita (tokens) ei tarvita lomakkeisiin.

**SQLite ilman C-kääntäjää.** `github.com/glebarez/sqlite` käyttää
`modernc.org/sqlite`-ajuria, joka on SQLite käännettynä puhtaaksi Go:ksi.
Siksi `CGO_ENABLED=0` toimii ja binääri on staattinen.
