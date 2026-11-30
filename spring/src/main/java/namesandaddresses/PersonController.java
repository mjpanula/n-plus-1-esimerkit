package namesandaddresses;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Kontrolleri (controller). Neljä reittiä (route) näyttävät saman listan,
 * mutta tiedot haetaan tietokannasta eri hakustrategialla (fetch strategy).
 * Sivun yläosassa näkyy, montako SQL-kyselyä sivun lataus vaati.
 *
 * Konstruktori-injektio (constructor injection): Spring antaa riippuvuudet
 * (dependencies) automaattisesti. Muissa esimerkeissä riippuvuudet välitetään
 * käsin (Go: struct-kenttä, Python: Depends(), Clojure: funktion parametri).
 */
@Controller
public class PersonController {

    private final PersonRepository personRepository;
    private final PersonService personService;
    private final CountService countService;

    public PersonController(PersonRepository personRepository,
                            PersonService personService,
                            CountService countService) {
        this.personRepository = personRepository;
        this.personService = personService;
        this.countService = countService;
    }

    @GetMapping("/naive")
    public String naive(Model model) {
        return render(model, personRepository.findAllLazily(),
                "Naiivi laiska lataus (lazy loading) – N+1-ongelma",
                "Henkilöt haetaan yhdellä kyselyllä. Jokainen osoite on laiska proxy, "
                + "joka haetaan omalla kyselyllä, kun templaatti lukee person.address.street. "
                + "Hibernaten pysyvyyskonteksti (persistence context) muistaa jo haetut "
                + "osoitteet, joten kyselyitä on 1 + 200 eikä 1 + 1000.");
    }

    @GetMapping("/")
    public String list(Model model) {
        return render(model, personRepository.findAll(),
                "Eager loading: @EntityGraph",
                "Repositorion findAll() on annotoitu @EntityGraph(attributePaths = {\"address\"}). "
                + "Hibernate tekee LEFT OUTER JOINin: 1 kysely.");
    }

    @GetMapping("/sql")
    public String listSql(Model model) {
        return render(model, personService.findAllWithJoinFetch(),
                "Itse kirjoitettu kysely: JPQL JOIN FETCH",
                "SELECT p FROM Person p JOIN FETCH p.address: 1 kysely.");
    }

    @GetMapping("/batch")
    public String batch(Model model) {
        return render(model, personService.findAllWithBatchFetching(),
                "Erähaku (batch fetching): WHERE id IN (...)",
                "Henkilöt haetaan ensin. Osoitteet haetaan laiskasti, mutta 100 kerrallaan "
                + "IN-ehdolla (Session.setFetchBatchSize(100)): 1 + 2 = 3 kyselyä.");
    }

    private String render(Model model, List<Person> persons, String title, String description) {
        model.addAttribute("persons", persons);
        model.addAttribute("title", title);
        model.addAttribute("description", description);
        model.addAttribute("visits", countService.incrementAndCount());
        model.addAttribute("queryStats", new QueryStats());
        return "index"; // templates/index.html
    }
}
