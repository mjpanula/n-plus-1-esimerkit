(ns names-and-addresses.views
  "HTML-näkymät Hiccup-kirjastolla (vrt. Thymeleaf-templaatit).

  Hiccupissa HTML kirjoitetaan Clojure-vektoreina:
    [:li {:class \"x\"} \"teksti\"]  =>  <li class=\"x\">teksti</li>
  Erillistä templaattikieltä ei ole. Silmukat ja ehdot ovat tavallista
  Clojurea (for, when). hiccup2 escapaa merkkijonot automaattisesti (XSS-suojaus)."
  (:require [hiccup2.core :as h]
            [ring.middleware.anti-forgery :refer [*anti-forgery-token*]]))

(defn- csrf-field
  "Piilokenttä CSRF-tunnisteelle (vrt. Thymeleafin th:action, joka lisää sen
  automaattisesti). ring-defaults tarkistaa tunnisteen jokaisesta POSTista."
  []
  [:input {:type "hidden" :name "__anti-forgery-token" :value (force *anti-forgery-token*)}])

(defn- layout [title & body]
  (str "<!DOCTYPE html>\n"
       (h/html
        [:html {:lang "fi"}
         [:head
          [:meta {:charset "utf-8"}]
          [:title title]
          [:link {:rel "stylesheet" :href "/style.css"}]]
         (into [:body] body)])))

(defn persons-page
  [{:keys [title description visits persons query-log]}]
  (layout
   "Names and addresses (Clojure)"
   [:header
    [:h1 "Names and addresses " [:small "(Clojure: Ring + next.jdbc + HoneySQL)"]]
    [:form {:action "/logout" :method "post"} (csrf-field) [:button "Kirjaudu ulos"]]
    [:nav
     [:a {:href "/naive"} "/naive – N+1"]
     [:a {:href "/"} "/ – JOIN (HoneySQL)"]
     [:a {:href "/sql"} "/sql – oma SQL JOIN"]
     [:a {:href "/batch"} "/batch – erähaku (IN)"]]]
   [:main
    [:div.intro
     [:h2 title]
     [:p description]
     [:p "Käyntejä tämän istunnon (session) aikana: " [:b visits]]]
    [:ul.persons
     (for [{:keys [first-name last-name address]} persons]
       [:li first-name " " last-name " lives at " [:span (:street address)]])]
    [:section.stats
     "Tämän sivun lataus ajoi " [:strong (count query-log)] " SQL-kyselyä."
     [:details
      [:summary "Ensimmäiset kyselyt"]
      [:ol (for [q (take 5 query-log)] [:li [:code q]])]]]]))

(defn login-page [error?]
  (layout
   "Kirjaudu (Clojure)"
   [:form.login {:method "post" :action "/login"}
    (csrf-field)
    [:h1 "Kirjaudu sisään"]
    (when error? [:p.error "Väärä käyttäjätunnus tai salasana."])
    [:label "Käyttäjätunnus " [:input {:name "username" :autofocus true}]]
    [:label "Salasana " [:input {:name "password" :type "password"}]]
    [:button "Kirjaudu"]
    [:small "Testitunnus: hei / maailma"]]))
