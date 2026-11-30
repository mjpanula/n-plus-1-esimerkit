"""ORM-mallit (entities), vrt. Spring-esimerkin Person.java ja Address.java.

SQLAlchemy 2 -tyyli: Mapped[...] -tyyppivihjeet (type hints) kertovat
sarakkeiden tyypit, kuten Javan kenttien tyypit JPA:ssa.
"""

from sqlalchemy import ForeignKey
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


class Base(DeclarativeBase):
    """Kaikkien mallien yhteinen kantaluokka (vrt. @Entity-annotaatio)."""


class Address(Base):
    __tablename__ = "address"

    id: Mapped[int] = mapped_column(primary_key=True)  # vrt. @Id
    street: Mapped[str]

    # Käänteinen puoli (vrt. @OneToMany(mappedBy = "address")).
    persons: Mapped[list["Person"]] = relationship(back_populates="address")


class Person(Base):
    __tablename__ = "person"

    id: Mapped[int] = mapped_column(primary_key=True)
    first_name: Mapped[str]
    last_name: Mapped[str]
    # SQLAlchemyssä viiteavain (foreign key) on näkyvä kenttä mallissa.
    # JPA:ssa se on piilossa @ManyToOne-kentän takana.
    address_id: Mapped[int] = mapped_column(ForeignKey("address.id"))

    # vrt. @ManyToOne(fetch = FetchType.LAZY).
    # SQLAlchemyn oletus on lazy="select", eli laiska lataus (lazy loading):
    # osoite haetaan omalla SELECTillä, kun person.address luetaan.
    address: Mapped[Address] = relationship(back_populates="persons")
