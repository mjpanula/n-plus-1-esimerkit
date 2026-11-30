package main

// HTTP-käsittelijät (handlers), vrt. Spring-esimerkin PersonController.

import (
	"bytes"
	"context"
	"log"
	"net/http"
)

// pageData on templaatille annettava data (vrt. Springin Model).
type pageData struct {
	Title       string
	Description string
	Visits      int
	Persons     []Person
	Queries     *QueryLog
}

// fetchFunc on minkä tahansa repositoriometodin tyyppi.
type fetchFunc func(ctx context.Context) ([]Person, error)

// personsPage palauttaa käsittelijän, joka hakee henkilöt annetulla
// funktiolla ja näyttää ne. Funktio, joka palauttaa funktion (closure),
// on Go:ssa yleinen tapa välttää toistoa.
func (a *App) personsPage(fetch fetchFunc, title, description string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		persons, err := fetch(r.Context())
		if err != nil {
			http.Error(w, err.Error(), http.StatusInternalServerError)
			return
		}
		// Käyntilaskuri istunnossa (vrt. CountService ja HttpSession).
		// scs-kirjaston istunto on palvelinpuolen istunto (server-side session),
		// kuten HttpSession: data on palvelimen muistissa, evästeessä vain tunniste.
		visits := a.sessions.GetInt(r.Context(), "count") + 1
		a.sessions.Put(r.Context(), "count", visits)

		a.render(w, "index.html", pageData{
			Title:       title,
			Description: description,
			Visits:      visits,
			Persons:     persons,
			Queries:     queryLogFrom(r.Context()),
		})
	}
}

// render renderöi templaatin ensin puskuriin. Jos renderöinti epäonnistuu,
// käyttäjälle voidaan vielä palauttaa virhesivu eikä puolikasta HTML:ää.
func (a *App) render(w http.ResponseWriter, name string, data any) {
	var buf bytes.Buffer
	if err := a.templates.ExecuteTemplate(&buf, name, data); err != nil {
		log.Printf("template error: %v", err)
		http.Error(w, "template error", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_, _ = buf.WriteTo(w)
}
