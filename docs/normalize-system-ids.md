# Normalisering av eksisterende system-ID-er

Skriptet er laget for prosjektets Docker Compose-oppsett på én VM. Det kjøres
manuelt, og er ikke en automatisk Flyway-migrasjon. Sett først i drift versjonen
med automatisk system-ID og systemtype (Flyway V1.48 og V1.49).

## Forhåndsvisning

Fra prosjektmappen på VM-en:

```bash
bash scripts/normalize-system-ids.sh preview
```

Dette gjør ingen permanente databaseendringer og bruker ingen sekvensnumre.
Rapporten lagres i en ny undermappe av `.system-id-migration/`. Skriptet skriver
ut den nøyaktige kommandoen for å gjennomføre den viste planen.

Les rapporten før gjennomføring. Den viser:

- gammel ID, foreslått ny ID, navn og eksisterende systemtype
- antall systemreferanser som blir oppdatert på hvert felt
- ugyldige felt og referanser til systemer som ikke finnes

De to siste feillistene må være tomme. Ved slike feil avbrytes gjennomføring;
skriptet gjetter ikke hvilket system en ukjent referanse skulle peke til.
Hvis systemlisten eller sekvensen endres etter forhåndsvisningen, kan planen bli
utdatert. Lag da en ny forhåndsvisning.

Kun ID-er utenfor formatet `SYSTEM-[positivt heltall uten innledende nuller]`
endres. Allerede korrekte ID-er beholdes. Nye numre tildeles i sortert rekkefølge
etter gammel ID, etter høyeste eksisterende/reserverte nummer og historiske
standard-ID. Navn, beskrivelser og systemtype beholdes, inkludert manglende type.
Skriptet slår ikke sammen systemer eller fjerner duplikate registreringer.

## Gjennomføring

Kjør apply-kommandoen fra forhåndsvisningen, for eksempel:

```bash
bash scripts/normalize-system-ids.sh apply .system-id-migration/KJORINGSMAPPE/preview.txt
```

Erstatt stien med den faktiske rapportstien. Dette gir kort nedetid på VM-en.
Skriptet:

1. stopper de av tjenestene backend og frontend som kjørte
2. tar en full PostgreSQL-sikkerhetskopi i `before.dump` og kontrollerer at
   arkivet kan leses med `pg_restore --list`
3. låser de berørte tabellene og kontrollerer at planen fremdeles stemmer
4. endrer ID-er og referanser i én transaksjon
5. starter de samme applikasjonstjenestene igjen, også hvis gjennomføringen feiler

Andre applikasjonsinstanser, integrasjoner eller manuelle skrivinger til databasen
må være stanset under gjennomføringen. VM-skriptet styrer bare dette Compose-
prosjektets frontend og backend.

Hvis en SQL-kontroll feiler, rulles dataendringene, migreringsloggen og endring av
nummersekvensen tilbake samlet. En utdatert plan gir også feilkode og tilbakerulling.
Hvis omstart feiler, vises det en melding; kontroller med `npm run status`.
Behold hele kjøringsmappen og gjennomføringsrapporten ved feil.

## Hva oppdateres?

- `codelist.code` for SYSTEM-oppføringer
- `process.data.affiliation.products` og `disclosureDispatchers`
- tilsvarende felter i `dp_process`
- `information_type.data.orgMaster`
- `system_information.system_code`, med økt radversjon
- historikkens `audit_version.table_id` for de omnummererte kodeverkoppføringene

Feltene erstattes med eksakt ID-likhet. Det gjøres ingen global tekstutskifting:
for eksempel beholdes et team med samme kode og en beskrivelse som nevner gammel ID.
Rekkefølge og gjentakelser i systemlistene beholdes. Tomme, manglende og null-felter
forblir som før.

Historiske JSON-øyeblikksbilder beholdes uendret, og er fortsatt tilgjengelige fra
systemets nye ID. Hver endret oppføring får i tillegg en UPDATE-historikkrad med
aktør `system-id-migration`. Endrede rader får oppdatert endringstid og aktør.
Tabellen `system_id_migration_log` beholder gammel og ny ID, systemnavn,
kjøringens ID og tidspunkt. Et nytt kall etter vellykket normalisering gjør ingen
nye endringer dersom det ikke er opprettet nye oppføringer med eldre ID-format.

Gamle bokmerker, eksterne integrasjoner og tidligere eksporterte filer kan fortsatt
inneholde gamle ID-er. Disse må oppdateres ved hjelp av ID-oversikten; skriptet
oppretter ikke URL-videresendinger. Applikasjonens cache tømmes når backend starter
igjen. Kontroller systemlisten, en behandling, en opplysningstype og et system med
lagret systeminformasjon etterpå.

Sikkerhetskopier og rapporter inneholder databaseinnhold. Kjøringsmappen opprettes
med private filrettigheter og er utelatt fra Git. Ta vare på kopien etter kommunens
rutiner. Ved behov for full tilbakeføring: stans applikasjonen og gjenopprett
`before.dump` i en tom PostgreSQL-database gjennom vanlig gjenopprettingsprosedyre.
Ikke bytt bare kodeverk-ID-ene tilbake; referansene må følge med.

## Tester

Kommandoflyten testes uten ekte tjenester:

```bash
python3 scripts/test-normalize-system-ids.py
```

Databasetestene krever en eksplisitt angitt, separat PostgreSQL 16-testcontainer
med navn som begynner med `bk-system-id-cleanup-test`, bruker `bk_test` og
database `bk_test`. Eksempel på kjøring etter at en slik container er startet:

```bash
SYSTEM_ID_TEST_CONTAINER=bk-system-id-cleanup-test-db python3 scripts/test-normalize-system-ids.py
```

Testene oppretter og fjerner egne skjemaer i testdatabasen. De dekker blant annet
urørt forhåndsvisning/sekvens, alle referansefeltene, historikk, utdatert plan,
ugyldige referanser, idempotens og feil sent i transaksjonen.
