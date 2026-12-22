# Brukerveileder

Brukerveilederen åpnes fra «Brukerveileder» i venstremenyen. Eksisterende adresser og bokmerker under /veileder er beholdt. Den har elleve kapitler:

- /veileder/kom-i-gang
- /veileder/min-side
- /veileder/systemer
- /veileder/behandlinger
- /veileder/opplysninger-og-dokumenter
- /veileder/eksterne-virksomheter
- /veileder/kommunen-som-databehandler
- /veileder/begrepskatalogen
- /veileder/oversikt-og-kvalitet
- /veileder/administrasjon
- /veileder/begreper-og-sporsmal

Hvert emne har en stabil anker-ID slik at lenker kan deles til et bestemt avsnitt. Ukjente kapitteladresser gir 404. Et kjent kapittel som ikke er tilgjengelig i valgt visning gir en forklaring.

## Vedlikehold

Innholdet er samlet i apps/frontend/app/components/Guide/guideContent.ts og guideAdditionalContent.ts. Den første inneholder grunndelen og tilgangsfiltreringen; den andre inneholder de øvrige kapitlene og utfyllende behandlingsoppgaver. Hver oppgave har innledning, fremgangsmåte, forventet resultat og eventuelle merknader. Oppdater datoen når innholdet revideres. Behold eksisterende slug og artikkel-ID ved rene tekstendringer, slik at bokmerker virker.

En oppgave kan være public, signedIn, write, super eller admin. Veilederen bruker UserContext sine eksisterende kontroller for innlogging, skrivetilgang, Super og Admin. Dermed følger visningen også valgt arbeidsmodus. Super-innhold er felles for Super og Admin. Et systemansvar gir ikke i seg selv skrivetilgang.

Tilpassingen styrer hvilken hjelp som vises. Den endrer ingen tilganger og er ikke en sikkerhetsgrense for dokumentasjonsteksten. Bruk aldri reelle personopplysninger, interne hemmeligheter eller tilgangsnøkler i veiledningseksempler.

## Søk og forhåndsvisning

Søk skjer lokalt i tillatte kapitler og oppgaver, inkludert trinn og merknader. Treff viser en lenke til riktig emne. Administrator i administratormodus kan forhåndsvise andre tilganger. Forhåndsvisningen følger med mellom kapitlene mens veilederen er åpen; den endrer ingen rettigheter eller arbeidsmodus.

Lenken til tidligere ekstern veiledning er beholdt med informasjon om at innhold og skjermbilder kan avvike fra dagens løsning.

## PDF

«Last ned som PDF» lager hele veiledningen for gjeldende tilgang eller administratorens forhåndsvisning. Valgt kapittel og søkeord avgrenser ikke eksporten. PDF-en bruker de samme filtrerte dataene som nettsiden og inneholder ingen brukerregistreringer eller navn på innlogget bruker.

PDF-biblioteket lastes først når brukeren ber om eksport. Genereringen skjer lokalt i nettleseren uten en ny serverprosess eller eksterne PDF-tjenester. Eksporten har egen innholdsfortegnelse med sidetall, revisjonsdato og løpende sidenummerering. Innholdsfortegnelsen kan gå over flere sider.

Veiledningen har tekstbaserte fremgangsmåter for hovedfunksjonene i dagens grensesnitt. Skjermbilder kan legges til etter at de er tatt i et testmiljø med oppdiktede data; de må ha tekstalternativ og oppdateres ved vesentlige grensesnittendringer.

## Tester

Grensesnitttestene dekker anonym, innlasting, lesebruker, skrivetilgang, Super, Admin, endring av modus, forhåndsvisning, filtrert søk og PDF-feil. PDF-testen genererer faktiske PDF-er for alle tilgangsvariantene og kontrollerer at de kan åpnes. Settes BK_GUIDE_PDF_OUTPUT i testmiljøet, lagres testutgavene i oppgitt mappe for tekst- og layoutkontroll.
