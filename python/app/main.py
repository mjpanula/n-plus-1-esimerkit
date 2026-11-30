"""FastAPI-sovellus: reitit (routes), välikerrokset (middleware) ja käynnistys.

Käynnistys paikallisesti:  uvicorn app.main:app --port 8083
"""

import os
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import Depends, FastAPI, Form, Request
from fastapi.responses import RedirectResponse
from fastapi.staticfiles import StaticFiles
from fastapi.templating import Jinja2Templates
from sqlalchemy.orm import Session
from starlette.middleware.sessions import SessionMiddleware

from . import repository
from .auth import LoginRequired, check_credentials, current_user
from .database import get_db, init_db, query_log

BASE_DIR = Path(__file__).resolve().parent


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Ajetaan kerran käynnistyksessä (vrt. Springin sovelluskontekstin käynnistys)."""
    init_db()
    yield


app = FastAPI(lifespan=lifespan)
templates = Jinja2Templates(directory=BASE_DIR / "templates")
app.mount("/static", StaticFiles(directory=BASE_DIR / "static"), name="static")


# ---------------------------------------------------------------------------
# Välikerrokset (middleware)
# ---------------------------------------------------------------------------

@app.middleware("http")
async def count_queries(request: Request, call_next):
    """Luo jokaiselle pyynnölle oman SQL-kyselylistan (vrt. HandlerInterceptor)."""
    token = query_log.set([])
    try:
        return await call_next(request)
    finally:
        query_log.reset(token)


# Istunto (session). HUOM: Starletten SessionMiddleware tallentaa istunnon
# datan selaimen evästeeseen (cookie). Data on allekirjoitettu (signed), jotta
# sitä ei voi muuttaa, mutta sitä ei ole salattu. Tämä on asiakaspuolen
# istunto (client-side session). Springin HttpSession taas pitää datan
# palvelimella, ja evästeessä on vain tunniste (JSESSIONID).
# Middleware, joka lisätään viimeisenä, ajetaan ensimmäisenä, joten
# istunto on käytettävissä kaikkialla.
app.add_middleware(
    SessionMiddleware,
    secret_key=os.environ.get("SECRET_KEY", "vaihda-tama-tuotannossa"),
    same_site="lax",  # lieventää CSRF-hyökkäyksiä, ks. README
)


@app.exception_handler(LoginRequired)
async def redirect_to_login(request: Request, exc: LoginRequired):
    return RedirectResponse("/login", status_code=303)


# ---------------------------------------------------------------------------
# Henkilölistat: neljä hakustrategiaa
# ---------------------------------------------------------------------------
# Reittifunktiot ovat tavallisia (def, ei async def), koska SQLAlchemyn
# synkroninen Session käyttää blokkaavaa I/O:ta. FastAPI ajaa ne säiepoolissa.

def render(request: Request, persons, title: str, description: str):
    # Käyntilaskuri istunnossa (vrt. CountService ja HttpSession).
    request.session["count"] = request.session.get("count", 0) + 1
    # TemplateResponse renderöi templaatin HETI, kun Session on vielä auki.
    # Siksi laiska lataus toimii templaatissa.
    return templates.TemplateResponse(request, "index.html", {
        "persons": persons,
        "title": title,
        "description": description,
        "visits": request.session["count"],
        # Funktio, ei arvo: templaatti kutsuu sitä vasta listan jälkeen.
        "queries": lambda: query_log.get() or [],
    })


@app.get("/naive")
def naive(request: Request, db: Session = Depends(get_db), user: str = Depends(current_user)):
    return render(request, repository.find_all_lazily(db),
                  "Naiivi laiska lataus (lazy loading) – N+1-ongelma",
                  "select(Person) hakee vain henkilöt. Templaatti lukee person.address.street, "
                  "ja SQLAlchemy hakee jokaisen osoitteen omalla kyselyllä. Sessionin identity map "
                  "muistaa jo haetut osoitteet, joten kyselyitä on 1 + 200.")


@app.get("/")
def index(request: Request, db: Session = Depends(get_db), user: str = Depends(current_user)):
    return render(request, repository.find_all_eager(db),
                  "Eager loading: joinedload()",
                  "select(Person).options(joinedload(Person.address)) tekee LEFT OUTER JOINin "
                  "(vrt. @EntityGraph): 1 kysely.")


@app.get("/sql")
def sql(request: Request, db: Session = Depends(get_db), user: str = Depends(current_user)):
    return render(request, repository.find_all_with_sql(db),
                  "Itse kirjoitettu SQL: JOIN",
                  "text(\"SELECT ... FROM person p JOIN address a ...\") (vrt. JPQL JOIN FETCH): 1 kysely.")


@app.get("/batch")
def batch(request: Request, db: Session = Depends(get_db), user: str = Depends(current_user)):
    return render(request, repository.find_all_batched(db),
                  "Erähaku (batch fetching): selectinload()",
                  "select(Person).options(selectinload(Person.address)) hakee osoitteet yhdellä "
                  "WHERE id IN (...) -kyselyllä (vrt. @BatchSize): 2 kyselyä.")


# ---------------------------------------------------------------------------
# Kirjautuminen
# ---------------------------------------------------------------------------

@app.get("/login")
def login_form(request: Request, error: str | None = None):
    return templates.TemplateResponse(request, "login.html", {"error": error is not None})


@app.post("/login")
def login(request: Request, username: str = Form(), password: str = Form()):
    if not check_credentials(username, password):
        return RedirectResponse("/login?error", status_code=303)
    request.session.clear()  # vanha istuntodata pois (vrt. session fixation protection)
    request.session["user"] = username
    # 303 See Other: POST-pyynnön jälkeen selain tekee GET-pyynnön
    # (Post/Redirect/Get-malli).
    return RedirectResponse("/", status_code=303)


@app.post("/logout")
def logout(request: Request):
    request.session.clear()
    return RedirectResponse("/login", status_code=303)
