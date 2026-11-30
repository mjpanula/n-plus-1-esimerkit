(ns names-and-addresses.core
  "Names and addresses (Clojure): N+1-ongelma ja sen ratkaisut.

  Käynnistys paikallisesti: clojure -M -m names-and-addresses.core

  Ring-mallissa koko web-sovellus on funktio: pyyntö (map) -> vastaus (map).
    pyyntö:  {:request-method :get, :uri \"/\", :session {...}, :params {...}}
    vastaus: {:status 200, :headers {...}, :body \"<html>...\"}"
  (:require [names-and-addresses.auth :as auth]
            [names-and-addresses.db :as db]
            [names-and-addresses.repository :as repo]
            [names-and-addresses.views :as views]
            [next.jdbc :as jdbc]
            [reitit.ring :as ring]
            [ring.adapter.jetty :as jetty]
            [ring.middleware.defaults :refer [site-defaults wrap-defaults]])
  (:gen-class))

(defn- html [body]
  {:status 200 :headers {"Content-Type" "text/html; charset=utf-8"} :body body})

(defn persons-page
  "Palauttaa käsittelijän (handler), joka hakee henkilöt annetulla
  funktiolla (fetch) ja näyttää ne. Korkeamman asteen funktio
  (higher-order function) välttää toiston."
  [fetch title description]
  (fn [{:keys [session]}]
    ;; Yksi tietokantayhteys pyynnön ajaksi (vrt. pyyntökohtainen EntityManager).
    ;; with-open sulkee yhteyden lopuksi (vrt. Javan try-with-resources).
    (let [persons (with-open [conn (jdbc/get-connection db/datasource)]
                    (fetch (db/with-query-logging conn)))
          visits  (inc (:count session 0))]
      ;; Käyntilaskuri: palautetaan PÄIVITETTY istunto vastauksessa
      ;; (vrt. CountService, joka muuttaa HttpSessionia paikallaan).
      (-> (html (views/persons-page {:title       title
                                     :description description
                                     :visits      visits
                                     :persons     persons
                                     :query-log   @db/*query-log*}))
          (assoc :session (assoc session :count visits))))))

(defn wrap-query-log
  "Middleware: jokaiselle pyynnölle oma kyselylista (vrt. HandlerInterceptor).
  binding asettaa dynaamiselle muuttujalle arvon tämän säikeen ajaksi."
  [handler]
  (fn [request]
    (binding [db/*query-log* (atom [])]
      (handler request))))

;; Reitit (routes) ovat dataa: vektori polkuja ja niiden käsittelijöitä.
;; (vrt. @GetMapping-annotaatiot Springissä)
(def router
  (ring/router
   [["/login" {:get  (fn [req] (html (views/login-page (contains? (:query-params req) "error"))))
               :post auth/login}]
    ["/logout" {:post auth/logout}]
    ;; Ryhmä reittejä, joille kaikille lisätään kirjautumisvaatimus.
    ["" {:middleware [auth/wrap-require-login]}
     ["/naive" {:get (persons-page repo/find-all-naive
                                   "Naiivi silmukka – N+1-ongelma"
                                   "(jdbc/execute! db [\"SELECT * FROM person\"]) ja sitten mapv, joka hakee jokaiselle henkilölle osoitteen omalla kyselyllä. Identity mapia ei ole, joten kyselyitä on 1 + 1000.")}]
     ["/" {:get (persons-page repo/find-all-eager
                              "JOIN kyselynrakentajalla (HoneySQL)"
                              "{:select [...] :from [[:person :p]] :left-join [[:address :a] [:= :a.id :p.address-id]]} muunnetaan SQL:ksi (vrt. @EntityGraph): 1 kysely.")}]
     ["/sql" {:get (persons-page repo/find-all-with-sql
                                 "Itse kirjoitettu SQL: JOIN"
                                 "[\"SELECT ... FROM person p JOIN address a ...\"] (vrt. JPQL JOIN FETCH): 1 kysely.")}]
     ["/batch" {:get (persons-page repo/find-all-batched
                                   "Erähaku (batch fetching): WHERE id IN (...)"
                                   "Henkilöt haetaan ensin, sitten osoitteet yhdellä {:where [:in :id ids]} -kyselyllä (vrt. @BatchSize): 2 kyselyä.")}]]]))

(def app
  ;; -> ("threading macro") ketjuttaa middlewaret. Viimeisenä lisätty on
  ;; uloin, eli pyyntö kulkee ensin wrap-defaultsin läpi.
  (-> (ring/ring-handler router (ring/create-default-handler))
      wrap-query-log
      ;; site-defaults: istunnot (palvelinpuolen memory store), CSRF-suojaus
      ;; (anti-forgery), lomakeparametrit, staattiset tiedostot (resources/public)
      ;; ja turvallisuusotsakkeet. Paljon samaa kuin Spring Securityn oletuksissa.
      (wrap-defaults site-defaults)))

(defn -main [& _args]
  (db/init-db!)
  (let [port (parse-long (or (System/getenv "PORT") "8085"))]
    (println (str "Kuunnellaan osoitteessa http://localhost:" port " (tunnus: hei / maailma)"))
    (jetty/run-jetty #'app {:port port :join? true})))
