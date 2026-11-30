package namesandaddresses;

import java.util.ArrayList;
import java.util.List;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Laskee yhden HTTP-pyynnön aikana ajetut SQL-kyselyt.
 *
 * Hibernate kutsuu StatementInspectorin inspect-metodia jokaiselle
 * SQL-lauseelle ennen sen suorittamista (konfiguraatio:
 * application.properties). Kyselyt tallennetaan ThreadLocal-muuttujaan.
 * Servlet-mallissa (thread-per-request) yksi pyyntö käsitellään yhdessä
 * säikeessä, joten ThreadLocal on käytännössä "pyyntökohtainen muuttuja".
 *
 * Vastineet muissa esimerkeissä:
 *   Python: contextvars.ContextVar
 *   Node.js: AsyncLocalStorage
 *   Go: context.Context
 *   Clojure: dynaaminen muuttuja (^:dynamic) + binding
 */
public class QueryCounter implements StatementInspector {

    private static final ThreadLocal<List<String>> QUERIES =
            ThreadLocal.withInitial(ArrayList::new);

    @Override
    public String inspect(String sql) {
        QUERIES.get().add(sql);
        return sql; // SQL-lausetta ei muuteta
    }

    public static void reset() {
        QUERIES.remove();
    }

    public static List<String> queries() {
        return QUERIES.get();
    }
}
