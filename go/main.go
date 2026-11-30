// Names and addresses (Go): N+1-ongelma ja sen ratkaisut GORMilla.
//
// Käynnistys paikallisesti: go run .
// Kaikki osat kootaan tässä tiedostossa käsin. Spring Boot tekee saman
// automaattisesti (auto-configuration + dependency injection).
package main

import (
	"embed"
	"html/template"
	"io/fs"
	"log"
	"net/http"
	"os"
	"time"

	"github.com/alexedwards/scs/v2"
	"github.com/glebarez/sqlite"
	"gorm.io/gorm"
	"gorm.io/gorm/schema"
)

// go:embed sisällyttää tiedostot käännettyyn ohjelmaan. Lopputulos on yksi
// binääritiedosto, jossa on mukana templaatit, CSS ja SQL-skriptit.
//
//go:embed templates/*.html
var templateFS embed.FS

//go:embed static
var staticFS embed.FS

//go:embed db/schema.sql db/data.sql
var sqlFS embed.FS

// App sisältää sovelluksen riippuvuudet (dependencies).
type App struct {
	repo         *PersonRepository
	sessions     *scs.SessionManager
	templates    *template.Template
	passwordHash []byte
}

func main() {
	db := openDatabase(getenv("DB_PATH", "names.db"))

	sessions := scs.New() // oletuksena muistissa oleva istuntovarasto (memstore)
	sessions.Lifetime = 30 * time.Minute
	sessions.Cookie.SameSite = http.SameSiteLaxMode

	app := &App{
		repo:         &PersonRepository{db: db},
		sessions:     sessions,
		templates:    template.Must(template.ParseFS(templateFS, "templates/*.html")),
		passwordHash: mustHash("maailma"),
	}

	// Reitit (routes). Go 1.22:sta lähtien ServeMux tukee HTTP-metodeja ja
	// polkuparametreja suoraan (vrt. @GetMapping / @PostMapping).
	mux := http.NewServeMux()
	mux.Handle("GET /static/", http.FileServerFS(staticFS))
	mux.HandleFunc("GET /login", app.loginForm)
	mux.HandleFunc("POST /login", app.login)
	mux.HandleFunc("POST /logout", app.logout)

	protected := app.requireLogin
	mux.Handle("GET /naive", protected(app.personsPage(app.repo.FindAllNaive,
		"Naiivi silmukka – N+1-ongelma",
		"db.Find(&persons) hakee henkilöt, ja silmukka hakee jokaiselle osoitteen "+
			"db.Take(&address, id):llä. GORMissa ei ole identity mapia, joten kyselyitä on 1 + 1000.")))
	mux.Handle("GET /{$}", protected(app.personsPage(app.repo.FindAllEager, // {$} = vain "/"
		"Eager loading: Joins(\"Address\")",
		"db.Joins(\"Address\").Find(&persons) tekee LEFT JOINin (vrt. @EntityGraph): 1 kysely.")))
	mux.Handle("GET /sql", protected(app.personsPage(app.repo.FindAllWithSQL,
		"Itse kirjoitettu SQL: JOIN",
		"db.Raw(\"SELECT ... FROM person p JOIN address a ...\").Scan(&rows) (vrt. JPQL JOIN FETCH): 1 kysely.")))
	mux.Handle("GET /batch", protected(app.personsPage(app.repo.FindAllBatched,
		"Erähaku (batch fetching): Preload(\"Address\")",
		"db.Preload(\"Address\").Find(&persons) hakee osoitteet yhdellä WHERE id IN (...) "+
			"-kyselyllä (vrt. @BatchSize): 2 kyselyä.")))

	// Middleware-ketju luetaan sisältä ulospäin. Pyyntö kulkee järjestyksessä
	// CrossOriginProtection -> istunto -> kyselylaskuri -> reititin.
	var handler http.Handler = mux
	handler = withQueryLog(handler)
	handler = sessions.LoadAndSave(handler)
	// CSRF-suojaus (Go 1.25+): hylkää toiselta sivustolta tulevat
	// POST-pyynnöt selaimen Sec-Fetch-Site-/Origin-otsakkeiden perusteella.
	handler = http.NewCrossOriginProtection().Handler(handler)

	addr := ":" + getenv("PORT", "8082")
	log.Printf("Kuunnellaan osoitteessa http://localhost%s (tunnus: hei / maailma)", addr)
	log.Fatal(http.ListenAndServe(addr, handler))
}

// openDatabase avaa SQLite-tietokannan ja ajaa schema.sql + data.sql.
func openDatabase(path string) *gorm.DB {
	db, err := gorm.Open(sqlite.Open(path), &gorm.Config{
		Logger:         sqlLogger{showSQL: getenv("SHOW_SQL", "true") == "true"},
		NamingStrategy: schema.NamingStrategy{SingularTable: true}, // person, ei people
	})
	if err != nil {
		log.Fatal(err)
	}
	schemaSQL, _ := fs.ReadFile(sqlFS, "db/schema.sql")
	dataSQL, _ := fs.ReadFile(sqlFS, "db/data.sql")
	// Ajetaan GORMin alla olevalla database/sql-yhteydellä yhtenä transaktiona.
	sqlDB, err := db.DB()
	if err != nil {
		log.Fatal(err)
	}
	if _, err := sqlDB.Exec("BEGIN;\n" + string(schemaSQL) + string(dataSQL) + "\nCOMMIT;"); err != nil {
		log.Fatal(err)
	}
	return db
}

func getenv(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}
