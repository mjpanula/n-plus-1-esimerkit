package main

// Kirjautuminen (vrt. Spring-esimerkin SecurityConfiguration).
//
// Go:n standardikirjastossa ei ole valmista kirjautumista. Tässä se
// rakennetaan itse: istunto (scs-kirjasto), bcrypt ja middleware.

import (
	"net/http"

	"golang.org/x/crypto/bcrypt"
)

// Muistissa oleva käyttäjä (in-memory user): hei / maailma.
// Salasanasta tallennetaan vain bcrypt-tiiviste (hash).
const demoUser = "hei"

func mustHash(password string) []byte {
	hash, err := bcrypt.GenerateFromPassword([]byte(password), bcrypt.DefaultCost)
	if err != nil {
		panic(err)
	}
	return hash
}

// requireLogin on middleware, joka ohjaa kirjautumattoman käyttäjän
// /login-sivulle (vrt. .anyRequest().authenticated()).
func (a *App) requireLogin(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if a.sessions.GetString(r.Context(), "user") == "" {
			http.Redirect(w, r, "/login", http.StatusSeeOther)
			return
		}
		next.ServeHTTP(w, r)
	})
}

func (a *App) loginForm(w http.ResponseWriter, r *http.Request) {
	a.render(w, "login.html", map[string]any{"Error": r.URL.Query().Has("error")})
}

func (a *App) login(w http.ResponseWriter, r *http.Request) {
	username := r.FormValue("username")
	password := r.FormValue("password")
	// CompareHashAndPassword vie aina saman ajan, vaikka käyttäjä olisi väärä.
	if bcrypt.CompareHashAndPassword(a.passwordHash, []byte(password)) != nil || username != demoUser {
		http.Redirect(w, r, "/login?error", http.StatusSeeOther)
		return
	}
	// Uusi istuntotunniste kirjautuessa (session fixation protection).
	// Spring Security tekee tämän automaattisesti.
	if err := a.sessions.RenewToken(r.Context()); err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	a.sessions.Put(r.Context(), "user", username)
	// 303 See Other: Post/Redirect/Get-malli.
	http.Redirect(w, r, "/", http.StatusSeeOther)
}

func (a *App) logout(w http.ResponseWriter, r *http.Request) {
	_ = a.sessions.Destroy(r.Context())
	http.Redirect(w, r, "/login", http.StatusSeeOther)
}
