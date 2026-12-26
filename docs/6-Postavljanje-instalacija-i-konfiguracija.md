# 6. Postavljanje, instalacija i konfiguracija

**Cilj:** Detaljno dokumentirati topologiju izvođenja, postupak lokalne instalacije i konfiguracije iz izvornog koda te način javnog postavljanja i administracije programa. [README](../README.md) navodi javnu adresu i sažeti postupak lokalnog pokretanja; ova stranica donosi potpun inženjerski postupak koji osigurava točnu ponovljivost na drugom računalu.

Progi-Tours se postavlja kao **jedna Docker slika** koja sadrži Spring Boot poslužiteljsku aplikaciju i izgrađeni React klijent (ADR-04). Slika se izvodi kao web-usluga na platformi **Render**, a baza podataka je upravljani PostgreSQL na platformi **Neon**. Lokalno se poslužiteljski dio i klijent pokreću kao dva zasebna procesa (Spring Boot i Vite razvojni poslužitelj) uz lokalnu PostgreSQL bazu.

---

## 6.1 Prikaz razmještaja

**Cilj:** Prikazati okruženja izvođenja, raspodijeljene dijelove programa, spremište podataka i relevantne vanjske usluge. Njihovu komunikaciju i mrežne protokole prikažite jednim UML dijagramom razmještaja. Dok dijagram komponenata iz Poglavlja 4 prikazuje logičke odgovornosti, dijagram razmještaja pokazuje gdje se izvršni artefakti fizički ili virtualno izvode.

**Dijagram razmještaja:**

![Dijagram razmještaja sustava Progi-Tours](./assets/diagrams/6-1-touristagency-DD.svg)

**Slika 6.1. DD-01 Razmještaj sustava Progi-Tours (produkcijsko okruženje)**

**PlantUML izvor:** [izvor](./puml/6-1-touristagency-DD.puml)  
**Javno dostupna aplikacija:** [https://progi-tours.onrender.com](https://progi-tours.onrender.com) (vidi [README - Postavljanje](../README.md#deployment))

Dijagram prikazuje samo produkcijsko okruženje. Komponente s CMP-01 (odjeljak 4.2) nalaze se unutar artefakta `app.jar`, odnosno unutar jednog procesa u jednom kontejneru; klijent se izvodi u pregledniku korisnika nakon što ga preuzme s iste adrese.

**Analiza razmještaja:**

| Čvor | Što se na njemu izvodi | Komunikacija i protokol |
| --- | --- | --- |
| **Korisnički uređaj** (računalo, tablet, mobitel) | Web-preglednik izvodi React SPA (`index.html`, `assets/*.js`, `*.css`) preuzet s poslužitelja. Klijent poziva API relativnim putanjama (`/api/...`), pa ne treba konfiguraciju adrese poslužitelja. | HTTPS prema `progi-tours.onrender.com` (statički sadržaj, REST/JSON, sesijski kolačić `JSESSIONID`). Za prijavu preglednik se preusmjerava na pružatelja identiteta (HTTPS). |
| **Render web-usluga** (Docker okruženje, besplatni plan) | Renderov HTTPS posrednik završava TLS i prosljeđuje zahtjeve jednom Docker kontejneru (slika `eclipse-temurin:25-jre`). U kontejneru JVM izvodi `app.jar`: REST API, Spring Security s OAuth2 prijavom, zakazani zadatak zaključivanja rezervacija (`@Scheduled`, svakih 60 s), slanje e-pošte nakon događaja rezervacije te posluživanje izgrađenog klijenta iz `static/` (`SpaWebConfig`). | Posrednik → kontejner: HTTP na portu iz varijable `PORT` koju postavlja Render; aplikacija poštuje zaglavlja `X-Forwarded-*` (`server.forward-headers-strategy=framework`), pa OAuth2 povratna adresa koristi `https://`. |
| **Neon** (upravljani PostgreSQL) | Baza aplikacije sa shemom iz Flyway migracija `V1__init.sql` i `V2__AddSoftDelete.sql` i početnim podacima. | Spaja se isključivo poslužiteljski dio, JDBC vezom (PostgreSQL protokol preko TLS-a, port 5432). Preglednik nikada ne pristupa bazi izravno. |
| **Pružatelji identiteta** (Google, Microsoft Entra ID) | Vanjske usluge; autentikacija korisnika (OpenID Connect). | Preglednik ↔ pružatelj: HTTPS preusmjeravanje (OAuth 2.0 *authorization code*). Poslužitelj → pružatelj: HTTPS (zamjena koda za token, dohvat ključeva JWKS). |
| **Gmail SMTP** (`smtp.gmail.com`) | Vanjska usluga za dostavu potvrda i obavijesti o otkazivanju. | Poslužitelj → SMTP: SMTP uz STARTTLS na portu 587, s vremenskim ograničenjem od 5 s. |
| **MapTiler** | Vanjska usluga kartografskih pločica za stranicu karte (`/maps/{id}`). | Preglednik → MapTiler: HTTPS; poslužitelj ne sudjeluje. |

Razvojno računalo, GitHub repozitorij i Renderov postupak izgradnje slike nisu prikazani jer nisu dio izvođenja postavljene aplikacije; postupak izgradnje opisan je u odjeljku 6.3.

---

## 6.2 Lokalna instalacija i konfiguracija

**Cilj:** Omogućiti novom članu tima ili ocjenjivaču da iz čiste radne kopije repozitorija instalira i lokalno pokrene cijeli programski sustav, uključujući bazu podataka i početne podatke.

[README - Brzi početak](../README.md#quick-start) sadrži sažeti postupak; ovaj odjeljak dodaje stvaranje baze, opis varijabli, učitavanje početnih podataka i provjeru rada. Naredbe su napisane za Bash (Linux, macOS, Git Bash). U Windows PowerShellu umjesto `cp` koristite `Copy-Item`, a umjesto `./mvnw` koristite `.\mvnw.cmd`.

### 6.2.1 Preduvjeti i preuzimanje izvornog koda

| Alat | Verzija | Namjena |
| --- | --- | --- |
| JDK | 25 (npr. Eclipse Temurin 25) | Izgradnja i pokretanje poslužiteljskog dijela (`<java.version>25</java.version>` u [`pom.xml`](../backend/pom.xml)). |
| Maven | nije potrebna zasebna instalacija | Koristi se Maven Wrapper iz repozitorija (`backend/mvnw`, `backend/mvnw.cmd`), koji sam preuzima odgovarajuću verziju Mavena. |
| Node.js i npm | Node.js 20 (ista verzija kao u [`Dockerfile`](../Dockerfile)) i npm koji dolazi uz njega | Instalacija ovisnosti i pokretanje klijenta (React 19, Vite 8). |
| PostgreSQL | 17 | Lokalna baza; može se pokrenuti u Dockeru ili kao lokalna instalacija. Potreban je i klijent `psql` za učitavanje početnih podataka. |
| Docker | bilo koja novija verzija _(neobavezno)_ | Pokretanje PostgreSQL-a u kontejneru i provjera produkcijske slike (odjeljak 6.2.5). |
| Git | bilo koja novija verzija | Kloniranje repozitorija. |

Osim alata potrebni su i pristupni podaci vanjskih usluga: OAuth klijent registriran kod Googlea (Google Cloud Console) i/ili Microsofta (Microsoft Entra ID, *App registrations*) te Gmail račun za slanje e-pošte. Bez barem jednog OAuth klijenta aplikacija radi, ali se nije moguće prijaviti ni rezervirati.

Kloniranje repozitorija (sve daljnje putanje navedene su u odnosu na korijen repozitorija `ProgiProjekt-11.4/`):

```bash
git clone https://github.com/MatijaKovacic12/ProgiProjekt-11.4.git
cd ProgiProjekt-11.4
```

Struktura bitna za postavljanje:

| Putanja | Sadržaj |
| --- | --- |
| `backend/` | Spring Boot aplikacija (Maven); naredbe poslužiteljskog dijela pokreću se iz ove mape. |
| `backend/src/main/resources/application.properties` | Konfiguracija aplikacije; sve tajne vrijednosti čitaju se iz varijabli okruženja. |
| `backend/src/main/resources/db/migration/` | Verzionirane Flyway migracije sheme (`V1__init.sql`, `V2__AddSoftDelete.sql`). |
| `frontend/` | React/Vite klijent; naredbe klijenta pokreću se iz ove mape. |
| `db/` | Pomoćne SQL skripte: `SeedDatabase.sql` (ogledni podaci), `ClearDatabase.sql` (brisanje svih podataka) te `1.InitialDatabaseSetup.sql` i `2.AddSoftDelete.sql`, kopije migracija za čitanje koje se **ne izvode ručno**. |
| `Dockerfile` (korijen) | Višefazna izgradnja produkcijske slike (klijent + poslužitelj). |

### 6.2.2 Ovisnosti i konfiguracijske varijable

**Instalacija ovisnosti:**

```bash
# klijent (iz korijena repozitorija)
cd frontend
npm ci          # instalira točne verzije iz package-lock.json
cd ..

# poslužitelj: ovisnosti preuzima Maven Wrapper pri prvoj izgradnji ili pokretanju
cd backend
./mvnw -DskipTests package      # neobavezno; provjerava da se projekt prevodi
```

**Konfiguracija poslužiteljskog dijela.** Aplikacija pri pokretanju učitava datoteku `.env` iz radnog direktorija ili iz `backend/.env` (`spring.config.import` u `application.properties`). Stvarne varijable okruženja imaju prednost pred vrijednostima iz datoteke. Datoteka se stvara iz predloška [`backend/.env.example`](../backend/.env.example):

```bash
cd backend
cp .env.example .env     # zatim u .env upišite vlastite vrijednosti
```

| Varijabla | Uloga | Javna ili tajna | Kako se dobiva |
| --- | --- | --- | --- |
| `DB_URL` | JDBC adresa razvojne baze, npr. `jdbc:postgresql://localhost:5433/turisticka_agencija`. | Lokalna adresa nije tajna; produkcijska adresa je povjerljiva. | Određuje se pri stvaranju lokalne baze (6.2.3). |
| `DB_TEST_URL` | JDBC adresa zasebne baze za automatske testove (profil `test`), npr. `.../turisticka_agencija_test`. Aplikacija je ne koristi pri običnom pokretanju. | Kao `DB_URL`. | Stvara se uz razvojnu bazu (6.2.3). |
| `DB_USERNAME`, `DB_PASSWORD` | Korisnik i lozinka PostgreSQL računa aplikacije (u predlošku `agencija_app`). | Lozinka je **tajna**. | Postavlja ih sam programer pri stvaranju lokalne baze. |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | OAuth 2.0 klijent za prijavu Google računom. | ID klijenta nije tajan, a tajni ključ klijenta **je tajna**. | Google Cloud Console → *APIs & Services* → *Credentials* → *OAuth client ID* (vrsta *Web application*), uz ovlaštenu povratnu adresu `http://localhost:8080/login/oauth2/code/google`. Član tima može koristiti i timski klijent; vrijednosti dobiva od voditelja tima privatnim kanalom, nikada kroz repozitorij. |
| `MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET` | OAuth 2.0 klijent za prijavu Microsoft računom (poslovni, školski i osobni računi; krajnja točka `common`). Jedine varijable sa zadanom vrijednošću (`change-me`): bez njih aplikacija se pokreće, ali prijava Microsoft računom ne radi. | Tajni ključ klijenta **je tajna**. | Azure portal → Microsoft Entra ID → *App registrations*, podržani tipovi računa *any organizational directory and personal Microsoft accounts*, povratna adresa (platforma *Web*) `http://localhost:8080/login/oauth2/code/microsoft`; tajna se stvara u *Certificates & secrets*. Za povezivanje Microsoft identiteta s postojećim računom iste adrese e-pošte u *Token configuration* treba dodati opcionalnu tvrdnju `xms_edov`. |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Gmail račun preko kojeg se šalju potvrde i obavijesti (poslužitelj `smtp.gmail.com:587` zadan je u `application.properties`). | Lozinka je **tajna**. | `MAIL_PASSWORD` je lozinka aplikacije (engl. *app password*) Gmail računa s uključenom provjerom u dva koraka, a ne lozinka računa. Ako slanje ne uspije, rezervacija ostaje valjana, a pogreška se bilježi u zapisnik (NF-10). |
| `FRONTEND_URL` | Adresa klijenta na koju se korisnik preusmjerava nakon prijave (`/tours`) ili neuspjele prijave (`/login?error=true`). Lokalno `http://localhost:5173`. | Javna. | Lokalno se ne mijenja. |

**Konfiguracija klijenta.** Klijent ne treba adresu poslužitelja: u razvoju Vite prosljeđuje zahtjeve na `/api` poslužitelju na `http://localhost:8080` ([`vite.config.js`](../frontend/vite.config.js)), a prijava se pokreće izravno na `http://localhost:8080/oauth2/authorization/{provider}` ([`authClient.js`](../frontend/src/api/authClient.js)). Jedina varijabla klijenta navedena je u predlošku [`frontend/.env.example`](../frontend/.env.example):

```bash
cd frontend
cp .env.example .env.local     # upišite vlastiti MapTiler ključ
```

| Varijabla | Uloga | Javna ili tajna | Kako se dobiva |
| --- | --- | --- | --- |
| `VITE_MAPTILER_API_KEY` | Ključ za kartografske pločice MapTilera na stranici karte (`MapView.jsx`). Bez njega karta prikazuje poruku o nedostajućem ključu, a ostatak aplikacije radi normalno. | Vite ugrađuje vrijednost u izgrađeni JavaScript, pa je ključ **vidljiv u pregledniku**; ograničava se dopuštenim domenama u postavkama MapTiler računa. | Besplatni MapTiler račun → *API keys*. |

> **Upozorenje:** Datoteke `backend/.env` i `frontend/.env.local` navedene su u `.gitignore` i nikada se ne predaju u repozitorij. Predlošci `.env.example` sadrže samo nazive varijabli i zamjenske vrijednosti `promijeni-me`. Stvarne pristupne podatke i tajne ključeve nikada ne objavljujte u kodu, dokumentaciji, porukama predaje (engl. *commit*) ni zahtjevima za spajanje (engl. *pull request*).

### 6.2.3 Inicijalizacija baze podataka i migracije

Aplikacija očekuje PostgreSQL bazu `turisticka_agencija` i korisnika `agencija_app` koji je njezin vlasnik. Za automatske testove potrebna je i zasebna baza `turisticka_agencija_test`. Predložak koristi port **5433** kako se lokalna baza ne bi sukobila s eventualnom drugom PostgreSQL instalacijom na zadanom portu 5432. Ako koristite drugi port, promijenite ga u `DB_URL` i `DB_TEST_URL`.

**Mogućnost A: PostgreSQL u Dockeru** (iz bilo kojeg direktorija):

```bash
docker run -d --name progi-tours-db \
  -e POSTGRES_USER=agencija_app \
  -e POSTGRES_PASSWORD=<lozinka-iz-DB_PASSWORD> \
  -e POSTGRES_DB=turisticka_agencija \
  -p 5433:5432 \
  -v progi-tours-pgdata:/var/lib/postgresql/data \
  postgres:17

docker exec progi-tours-db createdb -U agencija_app turisticka_agencija_test
```

Imenovani volumen `progi-tours-pgdata` čuva podatke i nakon zaustavljanja ili brisanja kontejnera.

**Mogućnost B: lokalna PostgreSQL instalacija** (poslužitelj konfiguriran na portu 5433; naredbe se izvode kao administratorski korisnik `postgres`):

```bash
psql -h localhost -p 5433 -U postgres -c "CREATE ROLE agencija_app WITH LOGIN PASSWORD '<lozinka-iz-DB_PASSWORD>';"
psql -h localhost -p 5433 -U postgres -c "CREATE DATABASE turisticka_agencija OWNER agencija_app;"
psql -h localhost -p 5433 -U postgres -c "CREATE DATABASE turisticka_agencija_test OWNER agencija_app;"
```

Budući da je `agencija_app` vlasnik obje baze, ima sva prava potrebna za stvaranje tablica u shemi `public`; dodatne naredbe `GRANT` nisu potrebne.

**Migracije sheme.** Shema se **ne stvara ručno**. Pri svakom pokretanju poslužiteljskog dijela Flyway (`spring.flyway.enabled=true`) primjenjuje još neprimijenjene migracije iz `backend/src/main/resources/db/migration/` (`V1__init.sql` stvara sve tablice, `V2__AddSoftDelete.sql` dodaje logičko brisanje izleta i termina) i bilježi ih u tablicu `flyway_schema_history`. Zatim Hibernate provjerava odgovaraju li entiteti shemi (`spring.jpa.hibernate.ddl-auto=validate`); ako ne odgovaraju, aplikacija se ne pokreće. Datoteke `db/1.InitialDatabaseSetup.sql` i `db/2.AddSoftDelete.sql` samo su kopije migracija i ne smiju se izvoditi ručno, jer bi Flyway tada na postojećim tablicama pokušao ponovno izvesti migraciju. Nova promjena sheme dodaje se kao nova datoteka `V3__opis.sql`; već primijenjene migracije se ne mijenjaju.

**Početni podaci.** Aplikacija ne zahtijeva početne podatke da bi se pokrenula; korisnički račun nastaje pri prvoj prijavi (uloga `USER`). Za razvoj i demonstraciju skripta [`db/SeedDatabase.sql`](../db/SeedDatabase.sql) učitava ogledne korisnike svih uloga, kategorije, dodatne usluge, izlete s lokacijama, termine i rezervacije. Skripta se izvodi **nakon prvog pokretanja poslužiteljskog dijela** (kada tablice već postoje), iz korijena repozitorija:

```bash
psql -h localhost -p 5433 -U agencija_app -d turisticka_agencija -f db/SeedDatabase.sql
```

Skripta se izvodi kao jedna transakcija (`BEGIN … COMMIT`) s izričitim identifikatorima, a na kraju postavlja brojače identifikatora (`setval`) kako novi zapisi ne bi dobili zauzete identifikatore. Ponovno izvođenje nad punom bazom ne uspijeva zbog dvostrukih primarnih ključeva i ništa ne mijenja, pa podaci ne mogu biti učitani dvaput. Za vraćanje baze u početno stanje najprije se izvodi [`db/ClearDatabase.sql`](../db/ClearDatabase.sql), koja briše sve podatke i vraća brojače identifikatora na početak (`TRUNCATE … RESTART IDENTITY`), a zatim ponovno `SeedDatabase.sql`. Ogledni korisnici imaju izmišljene vanjske identitete (`example.com`) i služe samo za prikaz podataka; za prijavu se koristi vlastiti Google ili Microsoft račun.

### 6.2.4 Pokretanje i verifikacija

Procesi se pokreću ovim redoslijedom:

| Korak | Terminal i direktorij | Naredba | Adresa |
| --- | --- | --- | --- |
| 1. Baza | (Docker ili servis operacijskog sustava) | `docker start progi-tours-db` ako kontejner već postoji | `localhost:5433` |
| 2. Poslužiteljski dio | prvi terminal, `backend/` | `./mvnw spring-boot:run` | `http://localhost:8080` |
| 3. Klijent | drugi terminal, `frontend/` | `npm run dev` | `http://localhost:5173` |

Poslužiteljski dio je spreman kada se u zapisniku pojavi poruka `Started BackendApplication`. Pri prvom pokretanju zapisnik prikazuje i Flywayevu primjenu migracija V1 i V2.

**Provjera rada sustava:**

1. **API i baza:** otvorite `http://localhost:8080/api/trips` (ili `curl http://localhost:8080/api/trips`). Odgovor je JSON popis izleta: nakon učitavanja `SeedDatabase.sql` sadrži ogledne izlete (npr. _Nacionalni park Plitvička jezera_), a bez početnih podataka prazan popis `[]`.
2. **Klijent ↔ API:** otvorite `http://localhost:5173`. Popis izleta mora prikazati iste izlete kao korak 1, a filtri kategorija i dodatnih usluga popunjavaju se s `GET /api/categories` i `GET /api/additional-services`. U alatima za razvoj preglednika (kartica *Network*) zahtjevi na `/api/...` trebaju vraćati status 200.
3. **Prijava i trajno spremanje:** prijavite se Google ili Microsoft računom, otvorite izlet, odaberite termin, broj osoba i dodatnu uslugu te potvrdite rezervaciju. Rezervacija se mora pojaviti u "Moje rezervacije", a nakon ponovnog pokretanja poslužiteljskog dijela mora i dalje biti ondje. Isto se može provjeriti u bazi:

   ```bash
   psql -h localhost -p 5433 -U agencija_app -d turisticka_agencija \
     -c "SELECT id, broj_osoba, status, ukupna_cijena FROM rezervacija ORDER BY id DESC LIMIT 1;"
   ```

   Ako su postavljene varijable `MAIL_*`, na adresu računa stiže i potvrda rezervacije.
4. **Automatski testovi** _(neobavezno)_: iz direktorija `backend/` naredba `./mvnw test` pokreće jedinične i repozitorijske testove. Repozitorijski testovi koriste profil `test` i bazu iz `DB_TEST_URL`, na koju Flyway primjenjuje iste migracije.

**Gdje tražiti pogreške:**

- **Poslužiteljski dio se ne pokreće:** pregledajte izlaz u prvom terminalu. `Could not resolve placeholder 'DB_URL'` (ili druge varijable) znači da `backend/.env` ne postoji ili mu nedostaje varijabla. `Connection refused` ili `password authentication failed` upućuje na krivi port, korisnika ili lozinku baze. Pogreška Hibernateove provjere sheme (`Schema-validation`) znači da baza nije stvorena migracijama ili je shema mijenjana ručno.
- **Klijent ne prikazuje podatke:** u kartici *Network* preglednika provjerite odgovore na `/api/...`. Status 502/504 ili `ECONNREFUSED` u terminalu Vitea znači da poslužiteljski dio ne radi na portu 8080.
- **Prijava ne uspijeva:** pogreška `redirect_uri_mismatch` (Google) ili `AADSTS50011` (Microsoft) znači da povratna adresa kod pružatelja nije točno `http://localhost:8080/login/oauth2/code/{google|microsoft}`. Preusmjeravanje na `/login?error=true` znači da pružatelj nije poslao adresu e-pošte ili da adresa postoji uz drugog pružatelja, a nije potvrđena.
- **E-pošta ne stiže:** u zapisniku poslužiteljskog dijela potražite poruke `Slanje maila na … nije uspjelo` (`MailService`, `ReservationMailListener`).

### 6.2.5 Lokalna provjera produkcijske slike _(neobavezno)_

Prije predaje promjena koje utječu na izgradnju (npr. `Dockerfile`, ovisnosti, `SpaWebConfig`) istu sliku koja se postavlja na Render moguće je izgraditi i pokrenuti lokalno, iz korijena repozitorija:

```bash
docker build -t progi-tours .
docker run --rm -p 8080:8080 --env-file backend/.env \
  -e DB_URL=jdbc:postgresql://host.docker.internal:5433/turisticka_agencija \
  -e FRONTEND_URL=http://localhost:8080 \
  progi-tours
```

Unutar kontejnera `localhost` označava sam kontejner, pa se lokalnoj bazi pristupa preko `host.docker.internal` (na Linuxu uz dodatnu opciju `--add-host=host.docker.internal:host-gateway`). Aplikacija i klijent tada su dostupni na istoj adresi `http://localhost:8080`, kao u produkciji.

---

## 6.3 Javno postavljanje i administracija

**Cilj:** Dokumentirati točne korake za ponovljivo postavljanje cjelovitog programskog sustava na produkcijsku infrastrukturu u oblaku, uključujući smještenu bazu podataka i veze među postavljenim dijelovima. Kada je jasnije, povežite konfiguraciju koja već postoji u Gitu umjesto njezina prepisivanja.

| **Postavljeni podsustav** | **Infrastruktura i izvor koda**                                                                                                                                                                                                            | **Naredbe izgradnje i pokretanja**                                                                                                                                                                                                                           | **Konfiguracija i varijable okruženja**                                                                                                                                                                                                                                                           |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Klijentski dio**        | Nije zasebno postavljen: gradi se u prvoj fazi [`Dockerfile`](../Dockerfile) iz mape `frontend/` (grana `main`) i kopira u `static/` poslužiteljske aplikacije, pa se poslužuje s iste adrese `https://progi-tours.onrender.com` (ADR-04). | `npm install` i `npm run build` u slici `node:20-alpine`; izlazni direktorij `frontend/dist/` kopira se u `backend/src/main/resources/static/`.                                                                                                              | Adresa API-ja nije potrebna (relativne putanje `/api/...`). Jedina varijabla vidljiva pregledniku je `VITE_MAPTILER_API_KEY`, koja mora biti dostupna u trenutku izgradnje (vidi korak 3).                                                                                                        |
| **Poslužiteljski dio**    | Render *Web Service*, okruženje (engl. *runtime*) Docker, besplatni plan, jedna instanca. Izvor: GitHub repozitorij `MatijaKovacic12/ProgiProjekt-11.4`, grana `main`, `Dockerfile` u korijenu repozitorija.                               | Izgradnja: druga faza `Dockerfile`-a, `./mvnw clean package -DskipTests -Dmaven.compiler.proc=full` u slici `eclipse-temurin:25-jdk`. Pokretanje: `java -Dserver.port=${PORT:-8080} -jar app.jar` u slici `eclipse-temurin:25-jre`.                          | `PORT` (postavlja Render); `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`; `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET`; `MAIL_USERNAME`, `MAIL_PASSWORD`; `FRONTEND_URL=https://progi-tours.onrender.com`. Tajne se unose samo u Render → *Environment*. |
| **Baza podataka**         | Neon, upravljani PostgreSQL (projekt tima na Neon računu).                                                                                                                                                                                 | Shemu stvara Flyway pri pokretanju poslužiteljskog dijela (migracije `V1`, `V2` ugrađene u `app.jar`); prva primjena dogodila se pri prvom postavljanju na praznu bazu. Ogledni podaci učitani su jednom, ručno, u Neon SQL Editoru (`db/SeedDatabase.sql`). | Adresa, korisnik i lozinka baze iz Neon nadzorne ploče (*Connection Details*) unose se samo u varijable `DB_*` na Renderu. Veza zahtijeva TLS (`sslmode=require`).                                                                                                                                |

**CI i CD:** Projekt **nema kontinuiranu integraciju** ni definirani automatizirani tijek provjera: repozitorij ne sadrži GitHub Actions ni drugu CI konfiguraciju, a testovi se pokreću ručno (`./mvnw test`) prije otvaranja zahtjeva za spajanje. Render ima uključeno automatsko postavljanje (engl. *Auto-Deploy*) za granu `main`: svaka predaja ili spajanje u `main` pokreće izgradnju slike i postavljanje nove inačice. Budući da tom postavljanju ne prethode automatske provjere (izgradnja slike preskače testove, `-DskipTests`), to nije kontinuirano postavljanje (CD) u smislu definicije, nego automatsko postavljanje s ručnom provjerom kroz pregled koda.

**Varijable okruženja na Renderu** (Render → web-usluga → *Environment*). Vrijednosti dobiva ovlašteni održavatelj iz nadzornih ploča Neona, Google Cloud Consolea, Azure portala i Gmail računa tima te ih nikada ne zapisuje u repozitorij. Varijable postavljene na Renderu imaju prednost pred datotekom `.env`, koja se ionako ne kopira u sliku (`.dockerignore`).

| Varijabla | Svrha u produkciji | Vidljivost |
| --- | --- | --- |
| `DB_URL` | JDBC adresa Neon baze u obliku `jdbc:postgresql://<host-iz-Neona>/<naziv-baze>?sslmode=require`. Neon prikazuje adresu u obliku `postgresql://korisnik:lozinka@host/baza`; korisnik i lozinka izdvajaju se u zasebne varijable, a prefiks se mijenja u `jdbc:postgresql://`. | Tajna (poslužiteljski dio) |
| `DB_USERNAME`, `DB_PASSWORD` | Uloga (korisnik) Neon baze i njezina lozinka. | Tajna (poslužiteljski dio) |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Produkcijski OAuth klijent; povratna adresa `https://progi-tours.onrender.com/login/oauth2/code/google`. | Tajna (poslužiteljski dio) |
| `MICROSOFT_CLIENT_ID`, `MICROSOFT_CLIENT_SECRET` | Microsoft Entra ID registracija; povratna adresa `https://progi-tours.onrender.com/login/oauth2/code/microsoft`. | Tajna (poslužiteljski dio) |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Gmail račun i lozinka aplikacije za slanje e-pošte. | Tajna (poslužiteljski dio) |
| `FRONTEND_URL` | `https://progi-tours.onrender.com`: odredište preusmjeravanja nakon prijave; klijent i API dijele domenu. | Javna |
| `PORT` | Port na kojem kontejner sluša; postavlja ga Render (obično 10000), a `ENTRYPOINT` ga prosljeđuje kao `-Dserver.port`. Ne postavlja se ručno. | Javna |
| `VITE_MAPTILER_API_KEY` | Ključ kartografskih pločica; ugrađuje se u klijent u fazi `npm run build`. | Vidljiva pregledniku (nije tajna) |

### Postupak postavljanja

1. **Infrastruktura baze podataka:** U Neon nadzornoj ploči stvoriti projekt i bazu (PostgreSQL 17) te zabilježiti podatke veze iz *Connection Details* (host, naziv baze, uloga, lozinka). Tablice se ne stvaraju ručno: shemu stvara Flyway pri prvom pokretanju poslužiteljskog dijela (korak 2). Nakon prvog uspješnog postavljanja ogledni podaci učitavaju se **jednom**: sadržaj [`db/SeedDatabase.sql`](../db/SeedDatabase.sql) izvodi se u Neon SQL Editoru (ili `psql` vezom iz Neonove nadzorne ploče). Skripta se ne izvodi pri svakom postavljanju; ponovno izvođenje nad punom bazom ne uspijeva i ne mijenja podatke (6.2.3). Kasnije promjene sheme primjenjuju se isključivo novim Flyway migracijama koje se izvode automatski pri sljedećem postavljanju.
2. **Postavljanje poslužiteljskog dijela:** Render → *New* → *Web Service* → povezati GitHub repozitorij `MatijaKovacic12/ProgiProjekt-11.4`, granu `main`, okruženje *Docker*, korijenski direktorij prazan (korijen repozitorija) i putanju `./Dockerfile`, plan *Free*. Naredbe izgradnje i pokretanja ne upisuju se jer su definirane u `Dockerfile`-u. U *Environment* dodati sve varijable iz prethodne tablice osim `PORT`. Render gradi sliku (tri faze: klijent → `app.jar` s klijentom u `static/` → JRE slika) i pokreće kontejner. Uspješno pokretanje vidi se u zapisniku po Flywayevoj primjeni migracija i poruci `Started BackendApplication`. Javna adresa usluge je `https://progi-tours.onrender.com`.
3. **Izgradnja i objava klijentskog dijela:** Klijent se gradi unutar istog `Dockerfile`-a, pa nema zasebnog postavljanja ni javnog URL-a poslužitelja koji bi trebalo konfigurirati: klijent poziva API relativnim putanjama, a u produkcijskoj izgradnji prijavu pokreće na istoj domeni (`/oauth2/authorization/{provider}`). Vite ugrađuje `VITE_MAPTILER_API_KEY` u JavaScript u trenutku izgradnje, pa ključ mora biti dostupan fazi `npm run build`. Render varijable okruženja prosljeđuje Docker izgradnji kao argumente izgradnje (engl. *build arguments*) samo ako ih `Dockerfile` deklarira naredbom `ARG VITE_MAPTILER_API_KEY` u fazi `frontend-builder`; bez toga karta u produkciji prikazuje poruku o nedostajućem ključu.
4. **Završno povezivanje:** CORS nije potrebno konfigurirati jer klijent i API dijele domenu. Kod Googlea (*Authorized redirect URIs*) i u Microsoft Entra ID registraciji (*Redirect URIs*, platforma *Web*) dodati produkcijske povratne adrese `https://progi-tours.onrender.com/login/oauth2/code/google` i `.../microsoft`. U MapTiler računu dopustiti domenu `progi-tours.onrender.com`. Verifikacija: otvoriti `https://progi-tours.onrender.com` (prvo učitavanje nakon neaktivnosti može trajati do minute zbog uspavljivanja besplatnog plana), provjeriti da `https://progi-tours.onrender.com/api/trips` vraća JSON popis izleta, prijaviti se, napraviti rezervaciju i provjeriti je u "Moje rezervacije" nakon osvježavanja stranice, te provjeriti da je stigla potvrda e-poštom. Javna adresa navedena je u [`README.md`](../README.md#deployment).

### Pristup i administracija

- **Nadzor rada i zapisi pogrešaka:** Članovi tima s pristupom Render projektu u nadzornoj ploči web-usluge vide zapisnik izgradnje (*Events* → pojedino postavljanje) i zapisnik izvođenja (*Logs*) sa standardnim izlazom aplikacije, uključujući neuhvaćene iznimke i poruke o neuspjelom slanju e-pošte (`MailService`, `ReservationMailListener`). Pogreške poslovnih pravila vraćaju se klijentu kao `ErrorResponse` (`GlobalExceptionHandler`), pa se za pojedini neuspjeli zahtjev može pogledati i odgovor u alatima za razvoj preglednika. Stanje baze, opterećenje i SQL upiti pregledavaju se u Neon nadzornoj ploči (*Monitoring*, *SQL Editor*). Aplikacija nema zasebnu krajnju točku za provjeru stanja ni vanjski sustav za nadzor.
- **Upravljanje administratorskim ovlastima:** Uloge `ADMIN`, `ORGANIZER` i `GUIDE` dodjeljuje voditelj agencije kroz aplikaciju: na stranici `/agency-manager` (API `/api/manager/employees`) pronalazi korisnika po adresi e-pošte i mijenja mu ulogu (UC-19, FR-19). Korisnik se prije toga mora barem jednom prijaviti, a promjena vrijedi odmah jer se uloga čita iz baze pri svakom zahtjevu. Administratorsko sučelje nalazi se na `/admin`, organizatorsko na `/organizer`, a pregled vodiča na `/guide-dashboard`. Ulogu `MANAGER` aplikacija namjerno ne dopušta dodijeliti ni oduzeti (`RoleManagementService`), pa je ovlašteni održavatelj dodjeljuje izravno u bazi, u Neon SQL Editoru, nakon što se ta osoba prvi put prijavi: `UPDATE korisnik SET uloga = 'MANAGER' WHERE lower(email) = lower('<adresa-e-pošte>');`. Sustav nema zadane račune ni lozinke (prijava je isključivo preko vanjskih pružatelja), a ocjenjivačima tim na zahtjev dodjeljuje ulogu prema adresi e-pošte kojom su se prijavili (vidi [README](../README.md#deployment)).
- **Postupak ažuriranja:** Promjena se razvija na zasebnoj grani i spaja u `main` zahtjevom za spajanje uz pregled koda; testovi se pokreću lokalno (`./mvnw test`). Spajanje u `main` automatski pokreće Renderovo postavljanje (*Auto-Deploy*): nova slika se gradi, a nakon uspješnog pokretanja nove inačice Render na nju preusmjerava promet. Ako izgradnja ili pokretanje ne uspije, nastavlja raditi prethodna inačica, a uzrok se vidi u zapisniku postavljanja. Novu migraciju sheme Flyway primjenjuje pri pokretanju nove inačice, prije posluživanja zahtjeva. Ako migracija ne uspije, nova inačica se ne pokreće. Postavljanje je moguće pokrenuti i ručno (*Manual Deploy* → *Deploy latest commit*), a vratiti prethodnu inačicu kroz *Rollback* u popisu postavljanja.
- **Sigurnosne kopije i oporavak:** Tim nije konfigurirao zasebne sigurnosne kopije ni postupak oporavka baze. Shema se uvijek može ponovno stvoriti migracijama, a ogledni podaci skriptom `db/SeedDatabase.sql`, no podaci nastali radom aplikacije (korisnici, rezervacije) ne bi se time vratili.

---
