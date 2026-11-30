package namesandaddresses;

import java.util.List;

/**
 * Templaatille annettava olio, joka lukee QueryCounterin arvot VASTA kun
 * templaatti kutsuu gettereitä.
 *
 * Miksi näin? Open Session In View -tilassa laiska lataus tapahtuu
 * templaatin renderöinnin aikana. Jos laskurin arvo luettaisiin jo
 * kontrollerissa, /naive-sivu näyttäisi vain yhden kyselyn.
 * Siksi laskuri on myös sijoitettu HTML-sivun loppuun.
 */
public class QueryStats {

    public int getCount() {
        return QueryCounter.queries().size();
    }

    public List<String> getFirstQueries() {
        List<String> all = QueryCounter.queries();
        return all.subList(0, Math.min(5, all.size()));
    }
}
