// Kirjautuminen (vrt. Spring-esimerkin SecurityConfiguration).
//
// Expressissä ei ole Spring Securityn kaltaista valmista kokonaisuutta.
// Kirjautuminen rakennetaan itse istunnon (express-session), bcryptin ja
// middlewaren avulla. (Isommissa sovelluksissa käytetään usein
// Passport.js-kirjastoa.)

import bcrypt from 'bcryptjs';

// Muistissa oleva käyttäjä (in-memory user): hei / maailma.
// Salasanasta tallennetaan vain bcrypt-tiiviste (hash).
const users = new Map([['hei', bcrypt.hashSync('maailma', 10)]]);

export async function checkCredentials(username, password) {
  const hash = users.get(username);
  return hash !== undefined && bcrypt.compare(password, hash);
}

/**
 * Middleware, joka vaatii kirjautumisen (vrt. .anyRequest().authenticated()).
 * Middleware on funktio (req, res, next). next() siirtää pyynnön
 * seuraavalle käsittelijälle. Jos next() jätetään kutsumatta, ketju katkeaa.
 */
export function requireLogin(req, res, next) {
  if (!req.session.user) {
    return res.redirect(303, '/login');
  }
  next();
}
