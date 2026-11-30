-- Tietokannan rakenne (schema). Sama kaikissa esimerkkiprojekteissa.
-- Ajetaan sovelluksen käynnistyessä: vanhat taulut pudotetaan ja luodaan
-- uudelleen, kuten Springin asetus spring.jpa.hibernate.ddl-auto=create-drop.

DROP TABLE IF EXISTS person;
DROP TABLE IF EXISTS address;

-- Address = "yksi"-puoli: yhdessä osoitteessa voi asua monta henkilöä.
CREATE TABLE address (
    id     INTEGER PRIMARY KEY,
    street VARCHAR(255) NOT NULL
);

-- Person = "monta"-puoli: viiteavain (foreign key) address_id osoittaa
-- address-tauluun. JPA:ssa tämä on @ManyToOne-suhde.
CREATE TABLE person (
    id         INTEGER PRIMARY KEY,
    first_name VARCHAR(255) NOT NULL,
    last_name  VARCHAR(255) NOT NULL,
    address_id INTEGER NOT NULL REFERENCES address (id)
);
