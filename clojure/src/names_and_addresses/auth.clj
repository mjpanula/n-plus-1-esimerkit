(ns names-and-addresses.auth
  "Kirjautuminen (vrt. Spring-esimerkin SecurityConfiguration).

  Ringissä istunto (session) on pyyntö-mapin avain :session. Sitä muutetaan
  palauttamalla vastaus-mapissa uusi :session. Mitään ei muuteta paikallaan,
  vaan istunto on tavallista dataa (functional approach)."
  (:require [buddy.hashers :as hashers]))

;; Muistissa oleva käyttäjä (in-memory user): hei / maailma.
;; Salasanasta tallennetaan vain bcrypt-tiiviste (hash).
(def ^:private users {"hei" (hashers/derive "maailma" {:alg :bcrypt+sha512})})

(defn check-credentials [username password]
  (boolean (some-> (get users username) (->> (hashers/check password)))))

(defn wrap-require-login
  "Middleware, joka ohjaa kirjautumattoman käyttäjän /login-sivulle
  (vrt. .anyRequest().authenticated()). Ringissä middleware on funktio,
  joka ottaa käsittelijän (handler) ja palauttaa uuden käsittelijän."
  [handler]
  (fn [request]
    (if (get-in request [:session :user])
      (handler request)
      {:status 303 :headers {"Location" "/login"}})))

(defn login [{:keys [params]}]
  (let [{:keys [username password]} params]
    (if (check-credentials username password)
      ;; :recreate true = uusi istuntotunniste (session fixation protection).
      {:status  303
       :headers {"Location" "/"}
       :session (with-meta {:user username} {:recreate true})}
      {:status 303 :headers {"Location" "/login?error"}})))

(defn logout [_request]
  ;; :session nil poistaa istunnon.
  {:status 303 :headers {"Location" "/login"} :session nil})
