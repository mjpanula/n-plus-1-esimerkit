// Names and addresses (Express.js): N+1-ongelma ja sen ratkaisut Sequelizellä.
//
// Käynnistys paikallisesti: npm install && npm start

import express from 'express';
import session from 'express-session';
import { promisify } from 'node:util';
import { initDb, queryLog } from './db.js';
import * as repository from './repository.js';
import { checkCredentials, requireLogin } from './auth.js';

const app = express();
app.set('view engine', 'ejs'); // templaatit kansiossa views/ (vrt. Thymeleaf)
app.set('views', 'views');

// ---------------------------------------------------------------------------
// Middleware-ketju. Expressissä middlewaret ajetaan siinä järjestyksessä,
// jossa ne rekisteröidään app.use():lla.
// ---------------------------------------------------------------------------
app.use('/static', express.static('public'));
app.use(express.urlencoded({ extended: false })); // lomakedata -> req.body

// Istunto (session). express-session on palvelinpuolen istunto
// (server-side session), kuten HttpSession: data on palvelimen muistissa
// (MemoryStore), evästeessä vain istuntotunniste.
// HUOM: MemoryStore ei sovi tuotantoon (muisti vuotaa, ei skaalaudu).
// Tuotannossa käytetään esim. Redis-varastoa (connect-redis).
app.use(session({
  secret: process.env.SESSION_SECRET ?? 'vaihda-tama-tuotannossa',
  resave: false,
  saveUninitialized: false,
  cookie: { httpOnly: true, sameSite: 'lax' }, // sameSite lieventää CSRF:ää
}));

// Jokaiselle pyynnölle oma SQL-kyselylista (vrt. Springin HandlerInterceptor).
app.use((req, res, next) => queryLog.run([], next));

// ---------------------------------------------------------------------------
// Henkilölistat: neljä hakustrategiaa
// ---------------------------------------------------------------------------

/** Palauttaa reitinkäsittelijän (route handler) annetulle hakufunktiolle. */
function personsPage(fetch, title, description) {
  // Express 5 välittää async-funktion virheet automaattisesti eteenpäin.
  return async (req, res) => {
    const persons = await fetch();
    // Käyntilaskuri istunnossa (vrt. CountService ja HttpSession).
    req.session.count = (req.session.count ?? 0) + 1;
    res.render('index', {
      persons,
      title,
      description,
      visits: req.session.count,
      queries: queryLog.getStore(),
    });
  };
}

app.get('/naive', requireLogin, personsPage(repository.findAllNaive,
  'Naiivi silmukka – N+1-ongelma',
  'Person.findAll() hakee henkilöt, ja silmukka kutsuu jokaiselle await person.getAddress(). '
  + 'Sequelizessa ei ole identity mapia, joten kyselyitä on 1 + 1000.'));

app.get('/', requireLogin, personsPage(repository.findAllEager,
  'Eager loading: include',
  'Person.findAll({ include: Address }) tekee LEFT OUTER JOINin (vrt. @EntityGraph): 1 kysely.'));

app.get('/sql', requireLogin, personsPage(repository.findAllWithSql,
  'Itse kirjoitettu SQL: JOIN',
  'sequelize.query("SELECT ... FROM person p JOIN address a ...") (vrt. JPQL JOIN FETCH): 1 kysely.'));

app.get('/batch', requireLogin, personsPage(repository.findAllBatched,
  'Erähaku (batch fetching): WHERE id IN (...)',
  'Henkilöt haetaan ensin, sitten kaikki osoitteet yhdellä Address.findAll({ where: { id: { [Op.in]: ids } } }) '
  + '-kyselyllä (vrt. @BatchSize): 2 kyselyä.'));

// ---------------------------------------------------------------------------
// Kirjautuminen
// ---------------------------------------------------------------------------

app.get('/login', (req, res) => {
  res.render('login', { error: 'error' in req.query });
});

app.post('/login', async (req, res) => {
  const { username, password } = req.body;
  if (!(await checkCredentials(username, password))) {
    return res.redirect(303, '/login?error');
  }
  // Uusi istuntotunniste kirjautuessa (session fixation protection).
  // Spring Security tekee tämän automaattisesti.
  await promisify(req.session.regenerate).call(req.session);
  req.session.user = username;
  res.redirect(303, '/'); // Post/Redirect/Get
});

app.post('/logout', async (req, res) => {
  await promisify(req.session.destroy).call(req.session);
  res.redirect(303, '/login');
});

// ---------------------------------------------------------------------------
// Käynnistys
// ---------------------------------------------------------------------------
await initDb(); // top-level await toimii ES-moduuleissa
const port = Number(process.env.PORT ?? 8084);
app.listen(port, () => {
  console.log(`Kuunnellaan osoitteessa http://localhost:${port} (tunnus: hei / maailma)`);
});

// Kontissa node on prosessi numero 1 (PID 1). Sellainen prosessi ei
// oletuksena reagoi SIGTERM-signaaliin, jolla `docker stop` pysäyttää kontin.
process.on('SIGTERM', () => process.exit(0));
