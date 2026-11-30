# Names and addresses: Python (FastAPI + SQLAlchemy)

Sama sovellus kuin `../spring`, toteutettuna Pythonilla.
Yleiskuvaus ja vertailutaulukot: [`../README.md`](../README.md).

- **FastAPI**: moderni web-kehys (web framework), joka perustuu
  tyyppivihjeisiin (type hints). Vrt. Spring MVC.
- **SQLAlchemy 2**: Pythonin suosituin ORM. Käsitteet ovat hyvin lähellä
  JPA:ta ja Hibernatea: Session ≈ EntityManager, identity map ≈ persistence
  context, ja laiska lataus toimii samoin.
- **Jinja2**: templaattikieli (vrt. Thymeleaf).
- **Uvicorn**: ASGI-palvelin, joka ajaa sovelluksen (vrt. upotettu Tomcat).

## Käynnistys

```bash
docker compose up --build
```

Avaa <http://localhost:8083> (tai <http://127.0.0.1:8083>), tunnus **hei / maailma**.

Ilman Dockeria (Python 3.12+):

```bash
python -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8083
```

`--reload` käynnistää palvelimen uudelleen, kun koodi muuttuu
(vrt. spring-boot-devtools).

## Tiedostot

| Tiedosto | Tehtävä | Spring-vastine |
|----------|---------|----------------|
| `requirements.txt` | riippuvuudet | `pom.xml` |
| `app/main.py` | sovellus, reitit, middleware, kirjautumisreitit | `PersonController`, `WebConfiguration` |
| `app/database.py` | Engine, Session, tietokannan alustus, kyselylaskuri | `application.properties`, `QueryCounter` |
| `app/models.py` | ORM-mallit | `Person.java`, `Address.java` |
| `app/repository.py` | neljä hakustrategiaa | `PersonRepository`, `PersonService` |
| `app/auth.py` | käyttäjä, salasanan tarkistus, kirjautumisvaatimus | `SecurityConfiguration` |
| `app/templates/*.html` | Jinja2-näkymät | `templates/index.html` |

## Neljä hakustrategiaa (`app/repository.py`)

```python
# /naive: 1 + 200 kyselyä (laiska lataus templaatissa)
db.scalars(select(Person))

# /: 1 kysely (LEFT OUTER JOIN), vrt. @EntityGraph
db.scalars(select(Person).options(joinedload(Person.address)))

# /sql: 1 kysely, itse kirjoitettu SQL
db.execute(text("SELECT p.first_name, p.last_name, a.street FROM person p JOIN address a ..."))

# /batch: 2 kyselyä (SELECT ... WHERE address.id IN (...)), vrt. @BatchSize
db.scalars(select(Person).options(selectinload(Person.address)))
```

SQLAlchemyssä on muitakin latausstrategioita (loader strategies):
`subqueryload`, `raiseload` (heittää virheen, jos suhdetta yritetään
ladata laiskasti, eli estää N+1:n kokonaan) ja `noload`. Strategian voi asettaa
myös mallin tasolla: `relationship(lazy="selectin")`.

## Huomioita

**Laiska lataus toimii kuten Springissä.** `select(Person)` palauttaa
henkilöt, joiden `address`-kenttää ei ole vielä ladattu. Kun Jinja2-templaatti
lukee `person.address.street`, SQLAlchemy hakee osoitteen. Session pysyy
auki templaatin renderöinnin ajan, koska `get_db()`-riippuvuus sulkee sen
vasta pyynnön lopuksi. Tämä vastaa Springin Open Session In View -tilaa.

**Pyyntökohtainen kyselylaskuri: `ContextVar`.** `database.py` rekisteröi
tapahtumankuuntelijan (event listener) `before_cursor_execute`, jota
SQLAlchemy kutsuu ennen jokaista SQL-lausetta. Lista tallennetaan
`ContextVar`iin, joka on Pythonin vastine Javan `ThreadLocal`ille.
`main.py`:n middleware asettaa jokaiselle pyynnölle oman listan.

**`def` vai `async def`?** FastAPI tukee molempia. Tavallinen `def`-funktio
ajetaan säiepoolissa (thread pool), kuten Servlet-mallissa. `async def`
ajetaan tapahtumasilmukassa (event loop), kuten Node.js:ssä. Tässä
käytetään `def`iä, koska SQLAlchemyn tavallinen Session on synkroninen.
SQLAlchemyssä on myös `AsyncSession`, **mutta siinä laiska lataus ei toimi**:
templaatissa ei voi tehdä `await`ia. Silloin suhteet on haettava
etukäteen (`selectinload`), mikä estää N+1:n rakenteellisesti.

**Istunto on evästeessä.** Starletten `SessionMiddleware` tallentaa
istunnon datan allekirjoitettuun evästeeseen (signed cookie), ei palvelimen
muistiin kuten Springin `HttpSession`. Data näkyy selaimelle
(base64-koodattuna), mutta sitä ei voi muuttaa, koska allekirjoitus ei
silloin täsmää. Siksi `SECRET_KEY` on pidettävä salassa.

**CSRF.** FastAPI:ssa ei ole sisäänrakennettua CSRF-suojausta. Tässä
esimerkissä sitä lieventää istuntoevästeen `SameSite=Lax`-asetus: selain ei
lähetä evästettä toiselta sivustolta tehdyn POST-pyynnön mukana.
Tuotannossa kannattaa käyttää esim. `starlette-csrf`-kirjastoa.

**Automaattinen API-dokumentaatio.** FastAPI tekee OpenAPI-kuvauksen
automaattisesti: <http://localhost:8083/docs>. (Tämä sovellus palauttaa
HTML:ää, joten dokumentaatio on suppea. JSON-rajapinnoissa ominaisuus
on hyvin hyödyllinen.)
