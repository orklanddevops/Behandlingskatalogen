# Intern begrepskatalog

Begrepskatalogen finnes under **Begrepskatalog** i hovedmenyen, på `/begreper`.
Den lagres i samme PostgreSQL-database som Behandlingskatalogen, i en egen
tabell (`LOCAL_CONCEPT`). Ingen separat tjeneste eller ekstern katalog kreves.

## Registrering og forvaltning

Et begrep har stabil UUID, navn, definisjon, begrepsforklaring, eksempler, kilder,
relasjoner til andre begreper, dato sist revidert, fagområde, begrepseier og status.
Forklaring, eksempler og kilder er fritekst som støtter linjeskift.
Begrepseier er navnet på ansvarlig person eller enhet, og fagområde er fritekst.
Dato sist revidert angis av redaktøren og endres ikke automatisk ved lagring.
Den tekniske lagringstiden og brukeren registreres separat.

Statuser: **Utkast**, **Til godkjenning**, **Godkjent**, **Utgått**.
Navn og definisjon kreves ved lagring. Godkjente begreper må i tillegg ha
begrepseier, fagområde og dato sist revidert. Fremtidig revisjonsdato avvises.
Brukere med WRITE, SUPER eller ADMIN kan opprette, endre og godkjenne;
det er ikke innført en egen godkjennerrolle eller krav om to forskjellige personer.
Begreper slettes ikke i første versjon; sett status til Utgått for å bevare referanser.

Alle katalogoppslag krever innlogging når applikasjonens sikkerhet er aktivert.
I utviklingsprofilen uten autentisering gjelder prosjektets eksisterende åpne
utviklingsoppsett. Ikke bruk denne profilen som tilgangskontroll i produksjon.

Relasjoner angir om målbegrepet er relatert, overordnet eller underordnet det
redigerte begrepet. Ved lagring opprettes motrelasjonen automatisk:
Relatert ↔ Relatert og Overordnet ↔ Underordnet. Endring og fjerning oppdaterer
begge begrepene i samme transaksjon. Øvrige metadata og sist revidert bevares på
målbegrepet, mens teknisk endringsstempel, audit og versjonsnummer oppdateres.
Uendrede motrelasjoner lagres ikke på nytt. Berørte begreper låses i fast
rekkefølge for å unngå at samtidige endringer overskriver hverandre. Mål må finnes og kan ikke være begrepet selv.
Samme relasjonstype til samme mål kan ikke registreres to ganger.

## Kobling til opplysningstyper

Det eksisterende feltet **Begrepsdefinisjon** søker i den lokale katalogen når
`client.term-catalog.enabled=false` (allerede satt i `compose.vm.yaml`).
Bare godkjente begreper tilbys og aksepteres på nye koblinger, også ved direkte
API-kall. Oppslag på ID fungerer også for begreper som senere er utgått eller
flyttet tilbake til utkast. Uendrede eksisterende koblinger kan beholdes ved
redigering av opplysningstyper. Ingen gamle begreps-ID-er migreres eller omskrives.

Den tidligere eksterne NAV-integrasjonen beholdes når
`client.term-catalog.enabled=true`. Dette aktiverer ikke lokal søking fra
opplysningstypefeltet; bruk false for den interne katalogen.

## Søkeforslag

Feltene «Søk etter begrep» og «Fagområde» foreslår eksisterende navn etter tre
tegn, med 300 ms pause etter siste tastetrykk og inntil ti ulike forslag.
Bruk piltaster og Enter, eller mus, for å velge. Escape lukker listen.
Fritekst og Søk-knappen fungerer også uten forslag. Valgt status avgrenser begge
forslagslistene; valgt fagområde avgrenser begrepsforslagene.
Fagområdeforslag hentes fra hele katalogen, ikke bare den viste resultatsiden.

## API

- `GET /concepts?query=ord&status=APPROVED&domain=Helse&page=0&size=20`
  søker i navn, definisjon, forklaring, eksempler, kilder, fagområde og eier.
  Tomt søk lister begreper. Status er valgfri; fagområde filtreres på hele navnet,
  uten forskjell på store og små bokstaver. Maks 100 treff per side.
- `GET /concepts/suggestions?query=hel&field=DOMAIN&status=APPROVED` gir inntil ti ulike forslag. field er NAME (standard) eller DOMAIN. Minst tre tegn kreves; kortere søk gir tom liste.
- `GET /concepts/{id}` henter alle metadata.
- `POST /concepts` oppretter et begrep med `{"version":null,"data":{...}}`.
- `PUT /concepts/{id}` erstatter metadata; send sist hentede `version`.
  Samtidige endringer gir HTTP 409.
- `GET /term/search/{søkeord}` er eksisterende søk for opplysningstyper
  (minst tre tegn, inntil 50 godkjente begreper).
- `GET /term/{id}` gir kompatibelt oppslag med id, name og description.

`data` har feltene name, definition, explanation, examples, sources, relations,
lastRevised (YYYY-MM-DD eller null), domain, owner og status.
Statusverdier: DRAFT, IN_REVIEW, APPROVED, DEPRECATED.
Relasjoner: `{"targetId":"UUID","type":"RELATED"}`, med type RELATED, BROADER eller NARROWER.
`relations` må være en liste, også når den er tom.

Lagring bruker eksisterende audit-mekanisme og optimistisk versjonskontroll.

## Produksjonssetting

Commit og push endringene. På VM-en, fra prosjektmappen, kjør `npm run update`.
Både backend og frontend må bygges. Flyway kjører
`V1.45__local_concepts.sql` og oppretter den nye tabellen.
Flyway kjører også `V1.46__bidirectional_concept_relations.sql`, som fyller inn
manglende motrelasjoner på eksisterende begreper uten å duplisere dem.
Migreringen øker versjonsnummer og oppdaterer teknisk endringsstempel bare på
begrepene som får nye relasjoner; faglig revisjonsdato endres ikke.
Ta vanlig databasesikkerhetskopi før produksjonssetting av migreringen.
Eksisterende data, innloggingsoppsett og eksterne begrepsreferanser beholdes.

Kontroller innlogging, opprett et utkast, fyll metadata og godkjenn begrepet.
Søk etter det fra en opplysningstype og lagre koblingen.
Sett begrepet til Utgått; det skal forsvinne fra nye valg, men fortsatt kunne
slås opp gjennom eksisterende referanser.
