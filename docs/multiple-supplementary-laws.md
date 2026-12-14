# Flere supplerende hjemler per behandlingsgrunnlag

## Bruk

Velg GDPR-grunnlaget én gang. Bruk **Legg til lov eller forskrift** for hver
supplerende hjemmel, velg loven og angi paragraf/kapittel og eventuell forklaring.
Lagre hjemmelen med **Legg til hjemmel**.

Hver lagret hjemmel vises som en rad med lovnavn og paragraftekst, og har egne
ikoner for redigering og sletting til høyre. GDPR-grunnlaget redigeres fortsatt
for hele gruppen. Et påbegynt hjemmelutkast må fullføres eller avbrytes før
behandlingsgrunnlaget kan lagres. Avbryt ved redigering beholder originalteksten.

Hjemmellisten er tilgjengelig for artikkel 6-valgene med krav om nasjonal lov,
og for artikkel 9. Eksisterende krav for artikkel 6 beholdes: minst én hjemmel
kreves for ART61C/ART61E. Alle hjemmelrader som legges til, må ha gyldig lovkode
og paragraftekst. Valg av grunnlag foretar ingen automatisk juridisk vurdering.

Forhåndsvisning og ordinær visning viser GDPR-grunnlaget én gang, etterfulgt av
hver lov og dens paragraftekst på egne linjer. Lovnavn og gjenkjente paragraf-
og kapittelhenvisninger har fortsatt Lovdata-lenker som åpnes i ny fane.
Samme lov kan brukes flere ganger med ulike paragraftekster.

## Lagring og eksisterende registreringer

Nytt format i hvert element av `legalBases`:

```json
{
  "gdpr": "ART61C",
  "supplementaryLaws": [
    { "nationalLaw": "LOV_2021_06_18_97", "description": "§ 2-1 Forklaring" },
    { "nationalLaw": "FORSKRIFT_2020_01_01_1", "description": "§ 3 Forklaring" }
  ]
}
```

Det gamle formatet med `nationalLaw` og `description` leses fortsatt. Eksisterende
rader skrives ikke om ved utrulling. Når en slik oppføring åpnes i skjemaet,
vises den som én hjemmel med uendret lovkode og tekst; ved lagring brukes
listeformatet. Beskrivelse uten lovvalg (for eksempel interesseavveining)
beholdes som beskrivelse av GDPR-grunnlaget.

API-et returnerer `supplementaryLaws` for både nye og gamle oppføringer, og
beholder de opprinnelige enkeltfeltene i svar for gamle lagrede oppføringer.
API-et tar fortsatt imot gamle enkeltoppføringer. Nye forespørsler må bruke
enten listeformatet eller det gamle enkeltfeltet, ikke begge samtidig.
Eldre API-klienter som redigerer data må oppdateres til å bevare hele listen;
de gamle enkeltfeltene representerer ikke flere hjemler.

Søk, visning av lovbruk, erstatning av lovkoder og Word-eksport omfatter alle
hjemlene. Behandlinger, opplysningskoblinger og utleveringer bruker samme format.

## Opprydding og utrulling

Flyway **V1.53** utvider `national_law_codes`, som brukes både av lovsøk/
brukskontroll, sletting av ubrukte lover og eksisterende databasevern ved lagring.
Kontrollen omfatter begge formater, alle hjemlene og avsluttede oppføringer.
Feilformede lovfelt stopper opprydding. Samtidige lagringer kan ikke legge til
en nylig slettet lov. Lovdatas søkeregister påvirkes ikke.

Ingen nye tabeller opprettes, og ingen eksisterende kode-ID-er eller
paragraftekster migreres. Gamle Flyway-filer skal ikke kjøres på nytt.

Oppdater **både backend og frontend** med prosjektets vanlige utrulling,
`npm run update`. V1.53 kjøres automatisk ved backendoppstart. Kontroller
etterpå en eksisterende registrering, legg til en ekstra hjemmel, og kontroller
forhåndsvisning, lagring og lovbruk.

## Tester

Frontendtestene dekker blant annet flere hjemler i artikkel 6 og 9, individuell
redigering/sletting, avbrutte utkast, påkrevd hjemmel, konvertering av gamle data,
visning og Lovdata-lenker.

`MultipleLegalBasisTest` tester validering og JSON-lagring for begge formater.
`NationalLawCleanupDatabaseTest` kjøres mot en separat PostgreSQL-database med
`BK_LOVDATA_TEST_DB` (bruker `bk_test`), og dekker reelle bruksspørringer,
opprydding, samtidighet og feilformede data. `CodeUsageServiceTest` dekker
erstatning av lovkoder uten endring i beskrivelsene.
