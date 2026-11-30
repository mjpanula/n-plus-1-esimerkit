package namesandaddresses;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

/**
 * Käyntilaskuri istunnossa (session). Sama kuin alkuperäisessä esimerkissä.
 *
 * HttpSession on palvelinpuolen istunto (server-side session): data on
 * palvelimen muistissa, ja selaimella on vain evästeessä (cookie) oleva
 * istuntotunniste (JSESSIONID).
 */
@Service
public class CountService {

    // Spring injektoi tähän proxyn, joka osoittaa aina nykyisen pyynnön
    // istuntoon, vaikka CountService itse on singleton.
    private final HttpSession session;

    public CountService(HttpSession session) {   // konstruktori-injektio
        this.session = session;
    }

    public int incrementAndCount() {
        Integer count = (Integer) session.getAttribute("count");
        int next = (count == null ? 0 : count) + 1;
        session.setAttribute("count", next);
        return next;
    }
}
