(ns names-and-addresses.db
  "Tietokantayhteys, SQL-kyselyjen laskuri ja tietokannan alustus.

  Clojure-maailmassa ei yleensä käytetä ORM:ää. Tietokannan rivit ovat
  tavallisia Clojure-mappeja (map), ei olioita, joilla on tila. next.jdbc on
  ohut kerros JDBC:n päällä. Se on sama JDBC, jota Hibernate käyttää
  Springissä konepellin alla."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [next.jdbc :as jdbc]))

(def db-path (or (System/getenv "DB_PATH") "names.db"))
(def show-sql? (= "true" (or (System/getenv "SHOW_SQL") "true")))

;; DataSource (vrt. Springin DataSource). SQLitessä yhteyden avaaminen on
;; kevyttä, joten yhteyspoolia (connection pool) ei tarvita.
(def datasource (jdbc/get-datasource {:dbtype "sqlite" :dbname db-path}))

;; ---------------------------------------------------------------------------
;; SQL-kyselyjen laskuri
;; ---------------------------------------------------------------------------
;; Dynaaminen muuttuja (dynamic var). binding antaa sille säiekohtaisen
;; (thread-local) arvon. Se on siis Clojuren vastine Javan ThreadLocalille.
;; core.clj:n middleware sitoo jokaiselle pyynnölle oman atomin.
(def ^:dynamic *query-log* nil)

(defn- log-sql
  "next.jdbc kutsuu tätä jokaiselle SQL-lauseelle (vrt. StatementInspector)."
  [_sym sql-params]
  (let [sql (first sql-params)]
    (when *query-log* (swap! *query-log* conj sql))
    (when show-sql? (println "SQL:" sql))))

(defn with-query-logging
  "Palauttaa yhteyden kääreen (wrapper), joka lokittaa jokaisen kyselyn."
  [connectable]
  (jdbc/with-logging connectable log-sql))

;; ---------------------------------------------------------------------------
;; Alustus
;; ---------------------------------------------------------------------------
(defn- sql-statements
  "Pilkkoo SQL-tiedoston yksittäisiksi lauseiksi. JDBC ajaa yhden lauseen
  kerrallaan. (Yksinkertainen ratkaisu: testidatassa ei ole puolipisteitä
  merkkijonojen sisällä.)"
  [resource]
  (->> (str/split (slurp (io/resource resource)) #";\s*\n")
       (map #(str/replace % #"(?m)^--.*$" ""))  ; poistetaan kommenttirivit
       (map str/trim)
       (remove str/blank?)))

(defn init-db!
  "Luo taulut ja lisää testidatan (vrt. spring.sql.init.mode=always).
  Huutomerkki nimen lopussa on Clojure-käytäntö: funktiolla on sivuvaikutus."
  []
  (jdbc/with-transaction [tx datasource]
    (doseq [stmt (concat (sql-statements "db/schema.sql")
                         (sql-statements "db/data.sql"))]
      (jdbc/execute! tx [stmt]))))
