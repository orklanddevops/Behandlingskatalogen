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

## Administratorimport fra data.norge.no

Under **Admin → Administrering av kodeverk → Importer begreper fra data.norge.no**
kan administratorer søke, forhåndsvise og importere ett begrep om gangen.
Direkte sideadresse: `/admin/codelist/concept-import`.
Vanlige brukere får ikke importvalget. Alle API-operasjonene krever ADMIN-rollen,
også søk og forhåndsvisning (ikke bare selve importen).

Søket sendes først når administratoren trykker Søk, med minst tre tegn, ti treff
per side og mellomlagring i ett minutt. Oppslag mellomlagres i fem minutter.
Digdirs søke-API har en dokumentert grense på ti oppslag per minutt; HTTP 429
vises som en beskjed om å vente, og blir ikke tolket som et tomt søkeresultat.
Nettverksfeil og ugyldig svarformat rapporteres som feil. Tilkoblings- og
forespørselstidsgrenser er henholdsvis ti og tjue sekunder.

Import bruker serverens kildeoppslag via FDK-ID, ikke metadata fra nettleseren.
Navn, definisjon, forklaring, eksempler, kilder og fagområde overføres når de finnes.
Bokmål prioriteres, med norsk, nynorsk og engelsk som alternativer.
Manglende navn/definisjon eller for lange felt blokkerer importen.
Ingen tekst kuttes stille for å passe i feltene.

Importerte begreper får alltid **Utkast**, tom lokal begrepseier og ingen lokal
revisjonsdato, uavhengig av kildens godkjenning. Fagansvarlig må gjennomgå
innholdet og fylle inn ansvar og revisjonsdato før lokal godkjenning.
Relasjoner hos kilden bevares som eksterne referanser i kildeinformasjonen;
de oppretter ikke automatisk andre lokale begreper eller lokale hierarkier.

Kilde-URI, FDK-ID, offentlig lenke, opprinnelig utgiver, språk, kildens status og
endringsdato samt importtidspunkt lagres separat i IMPORT_ORIGIN.
SOURCE_URI og FDK-ID har unike indekser, slik at også samtidige importer av samme
begrep avvises. Gjentatt import gir HTTP 409 og overskriver aldri lokale endringer.
Kildeinformasjonen er skrivebeskyttet gjennom det vanlige redigerings-API-et.

API (kun administrator):
- `GET /admin/concept-import/search?query=ansatt&page=0`
- `GET /admin/concept-import/{fdkId}` (forhåndsvisning)
- `POST /admin/concept-import/{fdkId}` (import som utkast)

Serveren kontakter bare konfigurerte Digdir-endepunkter; kilde-URI-er brukes ikke
som adresser for nettverksoppslag. HTTP-redirect følges ikke.
Standard endepunkter kan konfigureres med `client.fdk-concepts.search-url` og
`client.fdk-concepts.resource-url` ved behov, for eksempel i et testmiljø.
Utgående HTTPS til search.api.fellesdatakatalog.digdir.no og
resource.api.fellesdatakatalog.digdir.no må være tilgjengelig fra backend.

Produksjonssetting krever bygg av backend og frontend. Flyway-migreringen
`V1.47__concept_import_origin.sql` legger til to kolonner og unike indekser
i LOCAL_CONCEPT; eksisterende begreper og relasjoner beholdes.
