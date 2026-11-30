// Tietokantakyselyt (vrt. Spring-esimerkin PersonRepository ja PersonService).
//
// Kaikki neljä funktiota palauttavat saman listan henkilöitä osoitteineen
// muodossa { firstName, lastName, address: { street } }. Ne eroavat siinä,
// montako SQL-kyselyä tietojen hakeminen vaatii.

import { Op, QueryTypes } from 'sequelize';
import { sequelize } from './db.js';
import { Address, Person } from './models.js';

/**
 * /naive: N+1-ongelma.
 *
 * Ensin 1 kysely henkilöille. Sitten silmukassa await person.getAddress()
 * jokaiselle henkilölle. Sequelizessa ei ole identity mapia, joten sama
 * osoite haetaan monta kertaa: 1 + 1000 kyselyä.
 *
 * Huomaa myös, että await silmukassa ajaa kyselyt PERÄKKÄIN. Tämä on
 * Node.js-koodissa hyvin yleinen N+1-ongelman muoto.
 */
export async function findAllNaive() {
  const persons = await Person.findAll(); // SELECT ... FROM person
  const result = [];
  for (const person of persons) {
    const address = await person.getAddress(); // SELECT ... WHERE id = ? (x1000)
    result.push({ firstName: person.firstName, lastName: person.lastName, address });
  }
  return result;
}

/**
 * /: eager loading JOINilla (vrt. @EntityGraph).
 * include tekee LEFT OUTER JOINin: 1 kysely.
 */
export async function findAllEager() {
  return Person.findAll({ include: { model: Address, as: 'address' } });
}

/**
 * /sql: itse kirjoitettu SQL JOIN (vrt. JPQL JOIN FETCH).
 * sequelize.query palauttaa litteitä rivejä (plain objects): 1 kysely.
 */
export async function findAllWithSql() {
  const rows = await sequelize.query(`
    SELECT p.first_name, p.last_name, a.street
    FROM person p
    JOIN address a ON a.id = p.address_id`, { type: QueryTypes.SELECT });
  return rows.map((r) => ({
    firstName: r.first_name,
    lastName: r.last_name,
    address: { street: r.street },
  }));
}

/**
 * /batch: erähaku (batch fetching) käsin.
 *
 * Sequelizessa ei ole valmista erähakua belongsTo-suhteelle, joten se
 * tehdään itse: kerätään viiteavaimet ja haetaan osoitteet yhdellä
 * WHERE id IN (...) -kyselyllä. Tulos: 2 kyselyä.
 * (vrt. Hibernaten @BatchSize, SQLAlchemyn selectinload, GORMin Preload)
 *
 * Sama idea on DataLoader-kirjaston ytimessä. Sitä käytetään paljon
 * GraphQL-palvelimissa, joissa N+1 on erityisen yleinen.
 */
export async function findAllBatched() {
  const persons = await Person.findAll(); // 1. kysely
  const ids = [...new Set(persons.map((p) => p.addressId))]; // uniikit id:t
  const addresses = await Address.findAll({ where: { id: { [Op.in]: ids } } }); // 2. kysely
  const byId = new Map(addresses.map((a) => [a.id, a]));
  return persons.map((p) => ({
    firstName: p.firstName,
    lastName: p.lastName,
    address: byId.get(p.addressId),
  }));
}
