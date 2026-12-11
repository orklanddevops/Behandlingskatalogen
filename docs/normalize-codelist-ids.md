# Opprydding i lokale kodeverk-ID-er

Dette er et manuelt skript for eksisterende oppføringer i prosjektets Docker
Compose-oppsett på én VM. Det kjøres ikke automatisk ved utrulling. Databasen må
allerede være oppdatert til Flyway V1.50 (automatiske kodeverk-ID-er og
organisasjonsnummer).

## Omfang og unntak

| Kodeverk | Prefiks |
| --- | --- |
| Overordnede behandlinger (PURPOSE) | OBA |
| Avtaletyper (INFORMASJONSIKKERHET_CATEGORY) | AVT |
| Opplysningstypekategorier (CATEGORY) | OPK |
| Eksterne parter (THIRD_PARTY) | EP |
| Personkategorier (SUBJECT_CATEGORY) | PK |
| Lokale team (TEAM) | TEAM |
| Overføringsgrunnlag utenfor EU (TRANSFER_GROUNDS_OUTSIDE_EU) | OGR |
| Datatilgangsklasser (DATA_ACCESS_CLASS) | DTK |

Systemer holdes utenfor; de har `scripts/normalize-system-ids.sh`.
Nasjonalt lovverk, GDPR/behandlingsgrunnlag, sensitivitet og organisasjonskodeverkene
fra eADM holdes også helt utenfor.

Innenfor de valgte kodeverkene beholdes følgende:

- eksisterende ID-er med riktig prefiks og positivt nummer, også `OBA-034`
- den faste koden `OTHER` i overføringsgrunnlag
- team-ID-er på UUID-format, som kan identifisere eksterne Entra-/Teamkatalog-grupper

UUID-teamreferanser kan finnes uten en lokal TEAM-oppføring. Disse beholdes og
regnes ikke som ukjente lokale koder. Skriptet gjør ikke oppslag i Entra for å
bekrefte at gruppene fremdeles finnes. Andre ukjente referanser stopper
gjennomføring, slik at vi unngår å gjette hva de viser til.

Skriptet bruker en eksplisitt liste over lokale kodeverk. Det utleder ikke en ekstern
identitet fra navn eller beskrivelse. Les derfor ID-oversikten før gjennomføring,
og avklar eventuelle andre eksternt styrte koder før planen brukes.

Nye numre tildeles i sortert rekkefølge etter gammel ID, separat per kodeverk,
etter høyeste eksisterende nummer, reserverte sekvensnummer og historiske
kodeverk-ID. Det slås ikke sammen oppføringer, og navn, beskrivelser, systemtyper
og organisasjonsnumre beholdes. Organisasjonsnummer utledes ikke fra gammel ID.

## Forhåndsvisning

Fra prosjektmappen på produksjonsserveren:

```bash
bash scripts/normalize-codelist-ids.sh preview
```

Dette bruker en skrivebeskyttet transaksjon og endrer verken permanente data eller
nummerserier. Midlertidige hjelpetabeller og funksjoner finnes bare i psql-sesjonen.
En rapport lagres i `.codelist-id-migration/<kjøring>/preview.txt`.

Rapporten viser gammel og foreslått ny ID, navn og organisasjonsnummer, antall
referanser som oppdateres, koder som beskyttes og hele kodeverk som holdes utenfor.
Listen «Problemer» må være tom. Den viser blant annet feil JSON-format og ukjente
koder. ID-likhet kontrolleres innenfor riktig kodeverk, så samme gamle kode i to
kodeverk får separate nye ID-er.

Skriptet skriver ut den nøyaktige apply-kommandoen. Hvis oversikten er tom, er
gjennomføring ikke nødvendig.

## Gjennomføring

Bruk kommandoen fra forhåndsvisningen, for eksempel:

```bash
bash scripts/normalize-codelist-ids.sh apply .codelist-id-migration/KJORINGSMAPPE/preview.txt
```

Erstatt stien med faktisk rapportsti. Skriptet stopper de av backend og frontend
som kjørte, tar en full databasekopi i `before.dump` og kontrollerer at arkivet kan
leses. Deretter låses berørte tabeller og planen kontrolleres på nytt.

Endringer i kodeverk og nummerserier siden forhåndsvisningen kan gjøre planen
utdatert. I så fall avbrytes gjennomføringen og det må lages en ny forhåndsvisning.
Planer fra system-ID-skriptet kan ikke brukes her.

Alle ID-er, referanser, historikkoblinger, nye historikkrader, migreringsloggen og
sekvensendringer utføres i én transaksjon. En SQL-feil medfører samlet
tilbakerulling, også ved feil etter sekvensoppdateringen. Tjenestene som opprinnelig
kjørte startes igjen ved både suksess og feil.

Andre applikasjonsinstanser, integrasjoner og manuelle skrivinger til databasen må
være stoppet under gjennomføringen. Skriptet styrer bare backend og frontend i
dette Compose-prosjektet.

## Koblinger og historikk

Skriptet oppdaterer disse nøyaktige JSON-feltene:

| Tabell | Felter |
| --- | --- |
| PROCESS | purposes, commonExternalProcessResponsible, affiliation.productTeams, qualitySystemLinks.documents[].type |
| DP_PROCESS | externalProcessResponsible, affiliation.productTeams |
| POLICY | purposes, subjectCategories |
| INFORMATION_TYPE | categories, sources, productTeams |
| DISCLOSURE | recipient, productTeams |
| DOCUMENT | informationTypes[].subjectCategories, dataAccessClass |
| PROCESSOR | transferGroundsOutsideEU |
| SYSTEM_INFORMATION | responsibleTeam.id |

Kun eksakte ID-er i disse feltene erstattes. Fritekst, URL-er, system-ID-er,
leverandør-ID-er, organisasjonstilknytning og andre UUID-referanser endres ikke.
Rekkefølge og gjentakelser i listene beholdes, og tomme/manglende/null-felter
beholdes som før. Endret systeminformasjon får økt radversjon.

Gamle JSON-øyeblikksbilder i revisjonshistorikken beholdes uendret. Historikken til
en kodeverkoppføring kobles til den nye ID-en. Hver endret oppføring får også en
UPDATE-rad i historikken med aktør `codelist-id-migration`, og oppdatert
endringstid/-aktør. Rader uten endringer røres ikke.

Tabellen `codelist_id_migration_log` lagrer kjørings-ID, tidspunkt, kodeverk, gammel
og ny kode og navn. Nummerseriene flyttes frem etter omnummereringen og gjenbruker
ikke tildelte numre. En ny gjennomføring uten nye gamle koder gir ingen endringer.

## Etterkontroll og sikkerhetskopi

```bash
npm run status
```

Oppdater nettleseren med Ctrl+F5. Kontroller representative behandlinger,
opplysningstyper, dokumentmaler, utleveringer, eksterne parter og teamansvar på
systemer. Backend leser kodeverkbufferen på nytt ved oppstart.

Gamle bokmerker, eksterne integrasjoner og tidligere eksporterte filer kan
inneholde gamle ID-er. Bruk oversikten til å oppdatere disse; skriptet oppretter
ingen URL-videresendinger.

Behold hele kjøringsmappen. Den har private filrettigheter og er utelatt fra Git.
Rapporter og databasekopier må håndteres etter kommunens rutiner. Ved full
tilbakeføring: stans applikasjonen og gjenopprett `before.dump` i en tom
PostgreSQL-database gjennom vanlig gjenopprettingsprosedyre. Ikke endre bare
kodeverk-ID-ene tilbake uten tilhørende referanser.

## Tester

```bash
python3 scripts/test-normalize-codelist-ids.py
```

Dette tester kommandoflyten med en falsk Docker-kommando. Databasetestene aktiveres
bare ved eksplisitt testcontainer med navn som begynner med
`bk-codelist-id-cleanup-test`, bruker `bk_test` og database `bk_test`:

```bash
CODELIST_ID_TEST_CONTAINER=bk-codelist-id-cleanup-test-db python3 scripts/test-normalize-codelist-ids.py
```

Databasetestene bruker separate, midlertidige skjemaer i testdatabasen.
