# SkiMap: GPS-app voor skipistes op Wear OS

## Doel
Een Wear OS-app die tijdens het skiën je positie op de piste toont en je dag trackt (snelheid, hoogtemeters, afdalingen). De kaart werkt volledig offline. Het kaartpakket van een skigebied komt op de watch via een QR-code die je met je telefoon scant.

De Galaxy Watch 4 is alleen testapparaat. De app moet draaien op Wear OS in het algemeen (Pixel Watch, nieuwere Galaxy Watches, enz.).

## Gebruikersflow
1. In het skigebied staat een QR-code met een link: `https://<domein>/gebied/<areaId>` (placeholder-domein tot we er een hebben).
2. De telefoon-app scant de QR (CameraX + ML Kit), of de link opent de app via een App Link.
3. De telefoon haalt het kaartpakket op bij de backend.
4. De telefoon stuurt het pakket naar de watch via de Wear Data Layer (ChannelClient of Asset). Heeft de watch zelf internet, dan mag hij ook rechtstreeks downloaden.
5. De watch slaat het pakket lokaal op en gebruikt het offline.
6. Naast de QR komt later een zoeklijst van gebieden, voor als er geen QR in de buurt is.

## Modules
- `wear/`: watch-app (Kotlin, Jetpack Compose for Wear OS)
- `mobile/`: telefoon-app (QR scannen, pakket ophalen, naar watch sturen)
- `shared/`: kaartpakket-model en parsing, gebruikt door `wear` en `mobile`
- `backend/`: TypeScript op Fly.io, genereert en serveert kaartpakketten per skigebied

Placeholder package-naam: `nl.example.skimap` (makkelijk te vervangen, houd die op één plek).

## Technische keuzes
- Taal: Kotlin, Gradle met version catalog.
- Watch-UI: Compose for Wear OS. Donker thema, groot en leesbaar met handschoenen.
- Tracking: Health Services `ExerciseClient` met sporttype alpine skiing, plus Fused Location voor positie. Barometer voor hoogte.
- Minimale versie: Wear OS 3 (API 30). Dat is wat de Watch 4 draait.
- Geen Samsung-specifieke API's. Alleen Google/AndroidX, zodat het op elk Wear OS-horloge werkt.
- Batterij is kritiek: GPS-interval niet hoger dan nodig, scherm donker, geen onnodige wakelocks.

## Kaartpakket (versie 1)
Eén JSON-bestand per skigebied. Eenvoudig te debuggen, later eventueel comprimeren of naar protobuf.

```json
{
  "version": 1,
  "areaId": "ehrwald",
  "name": "Ehrwald",
  "bbox": [minLon, minLat, maxLon, maxLat],
  "generated": "2026-11-28T10:00:00Z",
  "attribution": "© OpenStreetMap contributors (ODbL)",
  "pistes": [
    { "id": "osm-way-123", "name": "...", "ref": "...", "difficulty": "novice|easy|intermediate|advanced|expert",
      "points": [[lat, lon, ele], ...] }
  ],
  "lifts": [
    { "id": "osm-way-456", "name": "...", "type": "gondola|chair_lift|drag_lift|...",
      "points": [[lat, lon, ele], ...] }
  ]
}
```

- Richting van een piste-lijn is de afdalingsrichting (zo staat het in OSM). Bewaar die volgorde.
- Lijnen vereenvoudigen (bijvoorbeeld Douglas-Peucker) om het pakket klein te houden.

## Databron
- Hoofdbron: OpenStreetMap via de Overpass API (`piste:type`, `piste:difficulty`, `aerialway`).
- Referentie voor opschoning en gebiedsgrenzen: OpenSkiMap (GeoJSON, code op GitHub `russellporter/openskimap.org`).
- Later voor live liftstatus: LiftRadar of de Outdooractive Open Data Hub. Eerst licentie en herkomst nagaan.
- Bronvermelding "© OpenStreetMap contributors" is verplicht en moet in de app zichtbaar zijn.

## Proefgebied
Ehrwald (Tirol, Oostenrijk). Check eerst de kwaliteit van de OSM-data daar voordat het formaat definitief wordt.

## Volgorde van werken
1. `wear`: tracker (snelheid, topsnelheid, afstand, hoogtemeters, aantal afdalingen, automatische lift/afdaling-detectie op hoogteverandering).
2. `shared` + `wear`: kaartpakket inlezen en tekenen (pistes in kleur naar moeilijkheid, liften, eigen positie). Eerst met een handgemaakt testpakket.
3. `backend`: script dat Overpass-data omzet naar een pakket (eerst voor Ehrwald), daarna een eenvoudige API.
4. `mobile`: QR scannen, pakket ophalen, naar de watch sturen.
5. Later: navigatie naar piste of lift (routegraaf), live liftstatus, zoeklijst van gebieden.

## Werkafspraken
- Bouw na elke stap met `./gradlew assembleDebug` en los fouten op voordat je verdergaat.
- Test op de Watch 4 via wifi-debugging: `adb pair`, `adb connect`, `./gradlew :wear:installDebug`.
- Houd stappen klein en laat na elke stap zien wat er te testen valt op de watch.
- GPS-gedrag kan alleen echt op de piste getest worden. Bouw daarom een simulatiemodus die een opgenomen track afspeelt, zodat logica ook thuis te testen is.
- Geen em dashes in teksten of UI-strings.
- Taal van de UI: Nederlands en Engels (strings in resources, niet hardcoded).
