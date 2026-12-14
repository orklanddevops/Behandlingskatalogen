# Søk og selektiv import fra Lovdata

Administrasjonssiden finnes under **Administrering av kodeverk → Importer lover
og forskrifter fra Lovdata**, på `/admin/codelist/law-import`. Søk, status,
forhåndsvisning, manuell oppdatering og import krever ADMIN når sikkerhet er aktivert.
Lokal utvikling med deaktivert applikasjonssikkerhet følger prosjektets vanlige oppsett.

## Bruk

1. Vent til søkegrunnlaget er klart, eller velg **Oppdater søkegrunnlag nå**.
2. Skriv minst tre tegn og velg eventuelt lover eller sentrale forskrifter.
3. Velg **Forhåndsvis** for å kontrollere metadata og åpne dokumentet hos Lovdata.
4. Velg **Legg til i kommunens lovregister** for ønskede nye oppføringer.

Søket dekker tittel, korttittel, Lovdata-ID, departement og rettsområde. Det er ikke
fulltekstsøk i paragrafene. Bare valgte dokumenter blir oppføringer i
NATIONAL_LAW og tilgjengelige i de ordinære registreringsskjemaene. Ingen lover
eller forskrifter blir automatisk valgt som behandlingsgrunnlag.

## Oppdatering og datagrunnlag

Backend henter disse to offentlige pakkene:

- https://api.lovdata.no/v1/publicData/get/gjeldende-lover.tar.bz2
- https://api.lovdata.no/v1/publicData/get/gjeldende-sentrale-forskrifter.tar.bz2

Hele pakkene lastes ned, men kun metadata beholdes i søkeregisteret. Arkivene
leses som datastrømmer i minnet uten å pakke ut filer på serveren. Nettverkskall,
responsstørrelse, arkivstørrelse, antall dokumenter og metadata er avgrenset.
HTML konverteres til ren tekst og vises ikke som HTML. For full tekst brukes
lenken til Lovdata.

Oppdateringen starter normalt **kl. 05.00 i Europe/Oslo** hver natt. Hvis det ikke
finnes et tidligere vellykket søkegrunnlag, startes også en første oppdatering
omtrent ett minutt etter oppstart. Backendoppstart blokkeres ikke av nedlasting.
En administrator kan starte samme jobb manuelt. Både lokal købeskyttelse og en
PostgreSQL-advisory-lås hindrer samtidig innlesing fra flere prosesser.

Begge pakker må være ferdig lest og validert før søkegrunnlaget erstattes samlet
i én databasetransaksjon. Hvis nedlasting, parsing eller publisering feiler,
beholdes siste fungerende grunnlag og tidspunktet for siste vellykkede oppdatering.
En vesentlig reduksjon i antall dokumenter (mer enn 30 prosent per dokumenttype)
eller færre enn minimum 100 lover / 1000 sentrale forskrifter avvises også.
Tersklene er en kontroll mot ufullstendige datapakker, ikke en juridisk vurdering.
Feil vises på administrasjonssiden og logges i backend.

Språkvarianter med samme Lovdata-ID samles til én oppføring. Bokmål foretrekkes,
deretter uspesifisert norsk, nynorsk og engelsk. Dette håndterer blant annet
Grunnlovens to språkversjoner. Duplikater i samme språk avvises som feil.

Oppføringer som ikke finnes i siste fullstendige pakke, beholdes i søkeregisteret
med available=false. De vises ikke i nye søk og kan ikke importeres fra en gammel
forhåndsvisning. Lokale lovoppføringer eller koblinger slettes ikke. Fravær fra en
pakke tolkes ikke automatisk som opphevelse.

Dette søkegrunnlaget omfatter ikke lokale kommunale forskrifter. Manuell
vedlikehold av kodeverket er fortsatt tilgjengelig.

Kilde: Lovdatas åpne data, NLOD 2.0. Informasjon om API:
https://lovdata.helpscoutdocs.com/article/440-hva-er-lovdata-api

## Eksisterende oppføringer og koblinger

Flyway V1.51 oppretter tre separate tabeller:

- `lovdata_document`: søkbare metadata og tilgjengelighet i siste pakke
- `lovdata_sync`: oppdateringsstatus, feil og siste vellykkede kjøring
- `lovdata_import`: kobling fra Lovdata-ID til valgt lokal NATIONAL_LAW-kode

Migrasjonen skriver ikke om eksisterende kodeverkoppføringer. Synkronisering
oppdaterer bare søkegrunnlaget og statusen; den overskriver aldri navn,
beskrivelser eller behandlingskoblinger i det lokale kodeverket.

Forhåndsvisning/import sammenligner med tidligere importkobling, standardiserte
og eldre Lovdata-koder, Lovdata-adresse/datoreferanse i eldre beskrivelser, og
eksakt normalisert tittel/korttittel når ingen lesbar identifikator finnes.
En gjenkjent eksisterende oppføring vises med sin lokale kode og beskrivelse,
og importknappen er deaktivert. Hvis flere eksisterende oppføringer samsvarer,
må administrator avklare dem; programmet slår dem ikke sammen.

Importen kontrollerer dette på nytt under transaksjonslås. Gjentatte eller
samtidige importforsøk er idempotente og returnerer eksisterende oppføring uten
å endre den. Hvis en eksisterende oppføring gjenkjennes ved selve importkallet,
kan en kildekobling lagres uten at kodeverkoppføringen endres.
Uidentifiserbare manuelt registrerte oppføringer kan kreve manuell avklaring;
det brukes ingen ukontrollert eller omtrentlig tekstmatching.

Nye lover får kode som `LOV_2018_06_22_83`, og forskrifter får kode som
`FORSKRIFT_2020_01_01_1`. Disse fungerer med eksisterende Lovdata-lenker.
Navnet settes fra korttittel, eventuelt full tittel, og beskrivelsen starter med
offisiell tittel. Det genereres ingen redaksjonell/juridisk forklaring automatisk.
Beskrivelsen kan redigeres lokalt etterpå. Eksisterende ID-er beholdes.

Nyregistrering bruker eksisterende kodeverktjeneste og revisjonshistorikk.
Bufferen oppdateres etter commit. Sletting av en ubrukt lokal oppføring fjerner
også dens importkobling, slik at den senere kan velges inn igjen.

## Fjerne ubrukte lovoppføringer

Under **Administrering av kodeverk → Nasjonale lover** kan en administrator velge
**Fjern ubrukte lover**. Dialogen viser navn, koder og antall før sletting må
bekreftes. Dette omfatter hele NATIONAL_LAW, også manuelt registrerte lover og
forskrifter. Lover som er referert fra behandlinger, opplysningskoblinger eller
utleveringer beholdes, også når disse oppføringene er avsluttet.

Bruk kontrolleres direkte i databasen. Hvis kandidatlisten, beskrivelser eller
antall lovoppføringer er endret siden forhåndsvisningen, avbrytes slettingen og
en ny forhåndsvisning må hentes. Sletting skjer samlet i én transaksjon og
registreres i den vanlige revisjonshistorikken. Bufferen tømmes for de slettede
kodene først etter vellykket commit.

Lovdatas søkeregister og nattlige oppdatering beholdes. Importkoblingen til en
slettet lov fjernes, slik at loven kan importeres igjen ved behov. Den nattlige
oppdateringen importerer ikke slettede lover automatisk på nytt.

Flyway V1.52 legger til databasekontroll av nye lovreferanser i JSON-feltene.
V1.53 utvider samme kontroll til flere supplerende hjemler per behandlingsgrunnlag
(se [flere supplerende hjemler](multiple-supplementary-laws.md)).
Dette hindrer at en samtidig lagring med en gammel buffer legger til en lov
som nettopp er slettet. Eksisterende historiske referanser til manglende koder
endres ikke og blokkerer ikke uvedkommende redigeringer. Feilformede lovfelt
stopper oppryddingen fremfor at bruk overses. Ved låskonflikt kan
administratoren hente ny forhåndsvisning og prøve igjen.

## Utrulling og innstillinger

Sett i drift både frontend og backend med vanlig `npm run update`. Flyway kjører
V1.51–V1.53 automatisk. Ingen gamle migrasjoner skal kjøres på nytt. Etter utrulling
kontrolleres status på import-siden og et søk etter et kjent regelverk.

Compose-oppsettet støtter disse valgene i `.env.vm`:

```dotenv
LOVDATA_ENABLED=true
LOVDATA_CRON="0 0 5 * * *"
```

`LOVDATA_ENABLED=false` stopper henting, men det lagrede søkegrunnlaget kan fortsatt
søkes i og brukes til selektiv import. Tilsvarende Spring-innstillinger er
`client.lovdata.enabled`, `client.lovdata.cron`,
`client.lovdata.initial-delay` (standard PT1M),
`client.lovdata.minimum-laws` og `client.lovdata.minimum-regulations`.
Kildene er faste HTTPS-adresser og kan ikke erstattes med en brukeroppgitt URL.

Oppdateringen kjører i backend, så backend må være i drift ved planlagt tidspunkt.
Ved en avbrutt prosess kan statusen vise kjøring en stund; etter 15 minutter vises
den som avbrutt og kan prøves på nytt. Gjeldende database-lås hindrer en ny faktisk
kjøring hvis den gamle fortsatt arbeider.

Denne første versjonen gir ikke automatiske juridiske endringsvurderinger,
varsling per behandling eller visning av full lovtekst.

## Tester

Frontendtestene dekker administratorgrensen, søk/filter/paginering,
forhåndsvisning, selektiv import, eksisterende oppføringer og feil.
Backendtestene dekker metadata, identitetsmatching, språkvarianter, størrelsesgrenser,
tilgangskontroll og oppdateringslåsing.

`LawImportDatabaseTest` og `NationalLawCleanupDatabaseTest` kan kjøres mot en separat PostgreSQL-testdatabase via
`BK_LOVDATA_TEST_DB` (bruker bk_test). Den tester reell JPA-lagring og historikk,
samtidig import, uendrede beskrivelser/koblinger, atomisk publisering og fravær
fra nyere søkegrunnlag. Oppryddingstesten dekker også bevaring av brukte lover,
rullering tilbake, endrede forhåndsvisninger og samtidig lagring. Vanlige komponenttester har nettoppdatering avslått.
`LOVDATA_LIVE_ARCHIVE_DIR` aktiverer parserprøve mot lokalt nedlastede pakker, og
`LOVDATA_LIVE_HTTP_TEST=true` aktiverer en eksplisitt prøve mot de to offentlige
HTTPS-endepunktene. Disse nettprøvene kjøres ikke som standard.
