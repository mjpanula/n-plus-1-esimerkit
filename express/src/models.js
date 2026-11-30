// ORM-mallit (vrt. Spring-esimerkin @Entity-luokat Person ja Address).

import { DataTypes } from 'sequelize';
import { sequelize } from './db.js';

export const Address = sequelize.define('Address', {
  street: { type: DataTypes.STRING, allowNull: false },
}, {
  tableName: 'address',
  timestamps: false, // Sequelize lisäisi muuten createdAt/updatedAt-sarakkeet
});

export const Person = sequelize.define('Person', {
  // field: sarakkeen nimi tietokannassa (vrt. JPA:n naming strategy)
  firstName: { type: DataTypes.STRING, field: 'first_name' },
  lastName: { type: DataTypes.STRING, field: 'last_name' },
}, {
  tableName: 'person',
  timestamps: false,
});

// Suhteet (associations).
// belongsTo = "monta-yhteen" (vrt. @ManyToOne). Viiteavain on person-taulussa.
// Sequelize lisää Person-olioihin metodin getAddress(), joka hakee osoitteen
// omalla kyselyllä. Se on Sequelizen "laiska lataus" (lazy loading). Haku ei
// tapahdu automaattisesti, koska JavaScriptissa tietokantahaku on aina
// asynkroninen (await).
Person.belongsTo(Address, { as: 'address', foreignKey: { name: 'addressId', field: 'address_id' } });
// hasMany = "yksi-moneen" (vrt. @OneToMany(mappedBy = "address")).
Address.hasMany(Person, { as: 'persons', foreignKey: { name: 'addressId', field: 'address_id' } });
