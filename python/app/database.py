"""Tietokantayhteys, istunnot (Session) ja SQL-kyselyjen laskuri.

Spring Bootissa vastaava konfiguraatio on application.propertiesissa.
Spring luo DataSourcen ja EntityManagerFactoryn automaattisesti.
SQLAlchemyssä ne luodaan itse:

    Spring / JPA                  SQLAlchemy
    ---------------------------   ---------------------------
    DataSource                    Engine (yhteyspooli, connection pool)
    EntityManagerFactory          sessionmaker
    EntityManager                 Session
    persistence context           identity map (Sessionin sisällä)
"""

import os
import sqlite3
from contextvars import ContextVar
from pathlib import Path

from sqlalchemy import create_engine, event
from sqlalchemy.orm import sessionmaker

DB_PATH = os.environ.get("DB_PATH", "names.db")
SQL_DIR = Path(__file__).resolve().parent.parent / "db"

# echo=True tulostaa jokaisen SQL-lauseen konsoliin (vrt. spring.jpa.show-sql=true).
engine = create_engine(
    f"sqlite:///{DB_PATH}",
    echo=os.environ.get("SHOW_SQL", "true") == "true",
    # FastAPI ajaa tavalliset (ei-async) reittifunktiot säiepoolissa
    # (thread pool), joten yhteys voi siirtyä säikeestä toiseen.
    connect_args={"check_same_thread": False},
)

SessionLocal = sessionmaker(bind=engine)


def get_db():
    """FastAPI-riippuvuus (dependency): yksi Session per HTTP-pyyntö.

    Vastaa Springin pyyntökohtaista EntityManageria (Open Session In View):
    Session suljetaan vasta, kun vastaus on valmis. Siksi laiska lataus
    toimii myös templaatissa.
    """
    with SessionLocal() as session:
        yield session


def init_db() -> None:
    """Luo taulut ja lisää testidatan (vrt. spring.sql.init.mode=always).

    Ajetaan sqlite3-moduulilla suoraan yhtenä transaktiona, koska 1200
    erillistä INSERTiä ilman transaktiota olisi hidasta.
    """
    script = (SQL_DIR / "schema.sql").read_text() + (SQL_DIR / "data.sql").read_text()
    with sqlite3.connect(DB_PATH) as conn:
        conn.executescript("BEGIN;\n" + script + "\nCOMMIT;")


# ---------------------------------------------------------------------------
# SQL-kyselyjen laskuri
# ---------------------------------------------------------------------------
# ContextVar on Pythonin vastine Javan ThreadLocalille. Se toimii myös
# asynkronisessa koodissa, jossa yksi säie palvelee montaa pyyntöä
# vuorotellen. main.py:n välikerros (middleware) asettaa jokaiselle
# pyynnölle oman listan.
query_log: ContextVar[list[str] | None] = ContextVar("query_log", default=None)


@event.listens_for(engine, "before_cursor_execute")
def _record_query(conn, cursor, statement, parameters, context, executemany):
    """SQLAlchemy kutsuu tätä ennen jokaista SQL-lausetta.

    Vastaa Hibernaten StatementInspectoria (Spring-esimerkin QueryCounter).
    """
    log = query_log.get()
    if log is not None:
        log.append(statement)
