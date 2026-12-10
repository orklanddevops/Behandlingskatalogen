# Flere ressurspersoner på IT

Systemansvar støtter flere ansatte i feltet Ressurspersoner på IT, med samme
ansattoppslag og flervalg som Systemadministratorer. Legg til flere ved å søke
på nytt. Hver valgt person kan fjernes separat.

API-et lagrer listen som `itResponsibles` i SYSTEM_INFORMATION.DATA.
Lagringsforespørsler sender `itResponsibleIds` (maksimalt 50 ID-er).
Nye valg valideres mot ansattregisteret. Allerede lagrede kontakter beholdes
ved oppslagsfeil, og duplikater fjernes.

Eksisterende JSON med ett `itResponsible` leses automatisk som en liste med én
person. Den første personen returneres fortsatt i det gamle enkeltfeltet.
Det trengs ingen ny tabell eller SQL-migrering. Ved neste lagring skrives listen
inn i det eksisterende JSON-feltet.

Utelatt liste i en forespørsel bevarer eksisterende valg; en eksplisitt tom
liste fjerner alle. Eldre klienter som bare sender `itResponsibleId` kan endre
den første personen uten å slette andre ressurspersoner.

Personlisten bevares ved redigering av andre faner og ved endring av
organisasjonsenhet. Rettigheter, endringshistorikk og versjonskontroll følger
eksisterende systeminformasjon.

Test lokalt med `npm run deploy`. Produksjonssetting krever både frontend og
backend; bruk vanlig `npm run update` på VM-en etter commit og push.
