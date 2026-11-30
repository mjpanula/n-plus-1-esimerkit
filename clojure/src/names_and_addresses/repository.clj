(ns names-and-addresses.repository
  "Tietokantakyselyt (vrt. Spring-esimerkin PersonRepository ja PersonService).

  Kaikki neljä funktiota palauttavat saman listan henkilöitä muodossa
  {:first-name .. :last-name .. :address {:street ..}}. Ne eroavat siinä,
  montako SQL-kyselyä tietojen hakeminen vaatii.

  Jokainen funktio saa ensimmäisenä parametrina tietokantayhteyden (db).
  Riippuvuudet välitetään parametreina, ei injektoida (vrt. Springin DI)."
  (:require [honey.sql :as sql]
            [next.jdbc :as jdbc]
            [next.jdbc.result-set :as rs]))

;; Sarakkeiden nimet Clojure-tyyliin: first_name -> :first-name
(def ^:private opts {:builder-fn rs/as-unqualified-kebab-maps})

(defn find-all-naive
  "/naive: N+1-ongelma.

  Ensin 1 kysely henkilöille, sitten JOKAISELLE henkilölle oma kysely.
  Ei identity mapia, joten kyselyitä on 1 + 1000.

  Clojuressa ei ole laiskaa latausta (lazy loading) tietokannasta, joten
  N+1 syntyy, kun jokaiselle riville haetaan lisätietoja map-funktiolla."
  [db]
  (let [persons (jdbc/execute! db ["SELECT * FROM person"] opts)]
    (mapv (fn [person]
            (assoc person :address
                   (jdbc/execute-one! db ["SELECT * FROM address WHERE id = ?"
                                          (:address-id person)]
                                      opts)))
          persons)))

(defn- row->person
  "Muuttaa JOIN-kyselyn litteän rivin sisäkkäiseksi mapiksi."
  [{:keys [first-name last-name street]}]
  {:first-name first-name :last-name last-name :address {:street street}})

(defn find-all-eager
  "/: JOIN HoneySQL-kyselynrakentajalla (query builder), vrt. @EntityGraph.

  HoneySQL:ssä kysely on Clojure-tietorakenne (map), joka muunnetaan
  SQL:ksi: (sql/format {...}) => [\"SELECT ... LEFT JOIN ...\"].
  Kyselyä voi siis muokata tavallisilla funktioilla (assoc, merge...).
  Tulos: 1 kysely."
  [db]
  (->> (jdbc/execute! db (sql/format {:select    [:p.first-name :p.last-name :a.street]
                                      :from      [[:person :p]]
                                      :left-join [[:address :a] [:= :a.id :p.address-id]]})
                      opts)
       (mapv row->person)))

(defn find-all-with-sql
  "/sql: itse kirjoitettu SQL-merkkijono, vrt. JPQL JOIN FETCH. Tulos: 1 kysely."
  [db]
  (->> (jdbc/execute! db ["SELECT p.first_name, p.last_name, a.street
                           FROM person p
                           JOIN address a ON a.id = p.address_id"]
                      opts)
       (mapv row->person)))

(defn find-all-batched
  "/batch: erähaku (batch fetching) käsin.

  Haetaan henkilöt, kerätään uniikit viiteavaimet ja haetaan osoitteet
  yhdellä WHERE id IN (...) -kyselyllä. Tulos: 2 kyselyä.
  (vrt. Hibernaten @BatchSize, SQLAlchemyn selectinload, GORMin Preload)"
  [db]
  (let [persons   (jdbc/execute! db ["SELECT * FROM person"] opts)
        ids       (distinct (map :address-id persons))
        addresses (jdbc/execute! db (sql/format {:select [:*]
                                                 :from   [:address]
                                                 :where  [:in :id ids]})
                                 opts)
        by-id     (into {} (map (juxt :id identity)) addresses)] ; {id osoite}
    (mapv #(assoc % :address (by-id (:address-id %))) persons)))
