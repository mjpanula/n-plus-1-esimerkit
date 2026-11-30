package main

// Tietokantakyselyt (vrt. Spring-esimerkin PersonRepository ja PersonService).
//
// Kaikki neljä funktiota palauttavat saman listan henkilöitä osoitteineen.
// Ne eroavat siinä, montako SQL-kyselyä tietojen hakeminen vaatii.
// Jokainen funktio saa kontekstin (ctx), jotta kyselylaskuri toimii.

import (
	"context"

	"gorm.io/gorm"
)

// PersonRepository kapseloi tietokantayhteyden. Go:ssa riippuvuudet
// annetaan structin kenttinä (vrt. Springin konstruktori-injektio, mutta
// "johdotus" (wiring) tehdään käsin main.go:ssa).
type PersonRepository struct {
	db *gorm.DB
}

// FindAllNaive: /naive, N+1-ongelma.
//
// Ensin 1 kysely henkilöille, sitten silmukassa 1 kysely JOKAISELLE
// henkilölle. GORMissa ei ole Hibernaten persistence contextin kaltaista
// välimuistia (identity map), joten sama osoite haetaan monta kertaa:
// 1 + 1000 kyselyä (JPA:ssa ja SQLAlchemyssä 1 + 200).
func (r *PersonRepository) FindAllNaive(ctx context.Context) ([]Person, error) {
	db := r.db.WithContext(ctx)
	var persons []Person
	if err := db.Find(&persons).Error; err != nil { // SELECT * FROM person
		return nil, err
	}
	for i := range persons {
		var address Address
		// SELECT * FROM address WHERE id = ? (silmukan sisällä!)
		if err := db.Take(&address, persons[i].AddressID).Error; err != nil {
			return nil, err
		}
		persons[i].Address = &address
	}
	return persons, nil
}

// FindAllEager: /, eager loading JOINilla (vrt. @EntityGraph).
//
// Joins("Address") tekee LEFT JOINin ja täyttää Address-kentän: 1 kysely.
func (r *PersonRepository) FindAllEager(ctx context.Context) ([]Person, error) {
	var persons []Person
	err := r.db.WithContext(ctx).Joins("Address").Find(&persons).Error
	return persons, err
}

// personRow on /sql-kyselyn tulosrivi. Raw SQL palauttaa "litteitä" rivejä.
type personRow struct {
	FirstName string
	LastName  string
	Street    string
}

// FindAllWithSQL: /sql, itse kirjoitettu SQL JOIN (vrt. JPQL JOIN FETCH).
//
// Raw(...).Scan(...) ajaa SQL:n sellaisenaan ja kopioi sarakkeet
// samannimisiin struct-kenttiin. Tulos: 1 kysely.
func (r *PersonRepository) FindAllWithSQL(ctx context.Context) ([]Person, error) {
	var rows []personRow
	err := r.db.WithContext(ctx).Raw(`
		SELECT p.first_name, p.last_name, a.street
		FROM person p
		JOIN address a ON a.id = p.address_id`).Scan(&rows).Error
	if err != nil {
		return nil, err
	}
	persons := make([]Person, len(rows))
	for i, row := range rows {
		persons[i] = Person{FirstName: row.FirstName, LastName: row.LastName,
			Address: &Address{Street: row.Street}}
	}
	return persons, nil
}

// FindAllBatched: /batch, erähaku (batch fetching).
//
// Preload("Address") hakee ensin henkilöt ja sitten kaikki tarvittavat
// osoitteet YHDELLÄ kyselyllä: SELECT * FROM address WHERE id IN (...).
// Tulos: 2 kyselyä (vrt. Hibernaten @BatchSize, SQLAlchemyn selectinload).
func (r *PersonRepository) FindAllBatched(ctx context.Context) ([]Person, error) {
	var persons []Person
	err := r.db.WithContext(ctx).Preload("Address").Find(&persons).Error
	return persons, err
}
