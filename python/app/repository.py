"""Tietokantakyselyt, vrt. Spring-esimerkin PersonRepository ja PersonService.

Kaikki neljä funktiota palauttavat saman listan henkilöitä osoitteineen.
Ne eroavat siinä, montako SQL-kyselyä tietojen hakeminen vaatii.
"""

from sqlalchemy import select, text
from sqlalchemy.orm import Session, joinedload, selectinload

from .models import Person


def find_all_lazily(db: Session) -> list[Person]:
    """/naive: N+1-ongelma.

    Kysely hakee vain henkilöt (1 kysely). Kun templaatti lukee
    person.address.street, SQLAlchemy hakee osoitteen laiskasti omalla
    SELECTillä (N kyselyä).

    Sessionin identity map toimii kuten Hibernaten persistence context:
    jo haettua osoitetta ei haeta uudelleen. Siksi kyselyitä on 1 + 200
    (eri osoitteiden määrä) eikä 1 + 1000.
    """
    return list(db.scalars(select(Person)))


def find_all_eager(db: Session) -> list[Person]:
    """/: eager loading JOINilla, vrt. @EntityGraph.

    joinedload() lisää kyselyyn LEFT OUTER JOINin ja täyttää
    person.address-kentät heti. Tulos: 1 kysely.
    """
    return list(db.scalars(select(Person).options(joinedload(Person.address))))


def find_all_with_sql(db: Session) -> list[dict]:
    """/sql: itse kirjoitettu SQL-kysely, vrt. JPQL "JOIN FETCH".

    text() ajaa SQL:n sellaisenaan. Tulos ei ole ORM-olioita, vaan rivejä,
    jotka muutetaan tässä templaatin odottamaan muotoon. Tulos: 1 kysely.

    (ORM-olioina sama onnistuisi: select(Person).join(Person.address)
     .options(contains_eager(Person.address)). Se on JOIN FETCHin tarkin vastine.)
    """
    rows = db.execute(text("""
        SELECT p.first_name, p.last_name, a.street
        FROM person p
        JOIN address a ON a.id = p.address_id
    """)).mappings()
    return [
        {"first_name": r["first_name"], "last_name": r["last_name"],
         "address": {"street": r["street"]}}
        for r in rows
    ]


def find_all_batched(db: Session) -> list[Person]:
    """/batch: erähaku (batch fetching), vrt. Hibernaten @BatchSize.

    selectinload() ajaa ensin henkilökyselyn ja sitten yhden lisäkyselyn:
    SELECT ... FROM address WHERE id IN (?, ?, ...). Tulos: 2 kyselyä.

    Tämä on usein JOINia parempi one-to-many-suhteissa, koska JOIN
    monistaisi "yksi"-puolen rivit.
    """
    return list(db.scalars(select(Person).options(selectinload(Person.address))))
