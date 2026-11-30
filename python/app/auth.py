"""Kirjautuminen (authentication), vrt. Spring-esimerkin SecurityConfiguration.

FastAPI:ssa ei ole Spring Securityn kaltaista valmista kokonaisuutta.
Kirjautuminen rakennetaan itse istunnon (session) ja riippuvuuden
(dependency) avulla.
"""

import bcrypt
from fastapi import Request

# Muistissa oleva käyttäjä (in-memory user), vrt. InMemoryUserDetailsManager.
# Salasana tallennetaan vain bcrypt-tiivisteenä (hash).
USERS: dict[str, bytes] = {
    "hei": bcrypt.hashpw(b"maailma", bcrypt.gensalt()),
}


def check_credentials(username: str, password: str) -> bool:
    hashed = USERS.get(username)
    return hashed is not None and bcrypt.checkpw(password.encode(), hashed)


class LoginRequired(Exception):
    """Heitetään, jos käyttäjä ei ole kirjautunut. main.py ohjaa /loginiin."""


def current_user(request: Request) -> str:
    """Riippuvuus (dependency), joka vaatii kirjautumisen.

    Lisätään reittiin parametrina: user: str = Depends(current_user).
    Vastaa Springin sääntöä .anyRequest().authenticated(). Erona on, että
    FastAPI:ssa suojaus lisätään jokaiseen reittiin erikseen.
    """
    user = request.session.get("user")
    if user is None:
        raise LoginRequired()
    return user
