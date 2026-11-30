package main

// ORM-mallit (vrt. Spring-esimerkin @Entity-luokat Person ja Address).
//
// GORM päättelee taulujen ja sarakkeiden nimet struct-kenttien nimistä:
// FirstName -> first_name, AddressID -> address_id. Taulujen nimet ovat
// yksikössä (person, address), koska main.go asettaa SingularTable: true.

// Address on "yksi"-puoli.
type Address struct {
	ID      uint
	Street  string
	Persons []Person // vrt. @OneToMany(mappedBy = "address"); GORM tunnistaa AddressID-kentästä
}

// Person on "monta"-puoli (vrt. @ManyToOne).
type Person struct {
	ID        uint
	FirstName string
	LastName  string
	// Viiteavain (foreign key) on näkyvä kenttä, kuten SQLAlchemyssä.
	AddressID uint
	// Osoitin (pointer) liittyvään olioon. GORMissa EI OLE laiskaa latausta
	// (lazy loading): jos kyselyssä ei pyydetä osoitetta (Joins/Preload),
	// kenttä jää nil-arvoksi. N+1-ongelma syntyy Go-koodissa yleensä
	// silmukasta, joka hakee jokaiselle riville lisätietoja (ks. repository.go).
	Address *Address
}
