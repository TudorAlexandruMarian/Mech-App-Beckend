# Punerea aplicației online (VPS + Docker)

Pe un singur server rulează patru containere:

| Container | Rol | Accesibil din internet |
|---|---|---|
| `caddy` | HTTPS automat (Let's Encrypt), trimite `/api/*` la backend și restul la frontend | da, porturile 80 și 443 |
| `frontend` | aplicația React compilată, servită de nginx | nu |
| `backend` | Spring Boot, profilul `prod` | nu |
| `db` | MySQL 8.4, datele într-un volum Docker | nu |

## 1. Ce îți trebuie

- **Un VPS cu Ubuntu 24.04**, minim 2 GB RAM (cu 1 GB, compilarea backend-ului poate eșua). De exemplu Hetzner, DigitalOcean sau Contabo.
- **Un domeniu sau subdomeniu** pe care îl poți îndrepta spre server, de exemplu `service.firma-ta.ro`. HTTPS nu funcționează doar cu adresa IP.

## 2. Domeniul

La firma de la care ai domeniul, adaugă o înregistrare DNS:

```
Tip: A    Nume: service (sau @)    Valoare: <IP-ul VPS-ului>
```

Verifică de pe calculatorul tău că numele răspunde cu IP-ul serverului:

```
nslookup service.firma-ta.ro
```

## 3. Pregătirea serverului (o singură dată)

Conectează-te la server:

```
ssh root@<IP-ul VPS-ului>
```

Pe server:

```bash
# actualizări
apt update && apt upgrade -y

# un utilizator obișnuit în loc de root
adduser mech
usermod -aG sudo mech

# Docker (scriptul oficial)
curl -fsSL https://get.docker.com | sh
usermod -aG docker mech

# firewall: doar SSH, HTTP și HTTPS
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw enable
```

Atenție: Docker poate ocoli `ufw` pentru porturile publicate de containere. În `docker-compose.yml` sunt publicate doar 80 și 443 (Caddy), deci MySQL și backend-ul nu ajung în internet.

Ieși și conectează-te din nou ca `mech`:

```
ssh mech@<IP-ul VPS-ului>
```

## 4. Codul

Cele două proiecte trebuie să fie unul lângă altul:

```bash
mkdir -p ~/mech && cd ~/mech
git clone https://github.com/TudorAlexandruMarian/Mech-App-Beckend.git
git clone https://github.com/TudorAlexandruMarian/Mech-Project.git
```

Dacă repo-urile sunt private, GitHub îți cere un token (Settings → Developer settings → Personal access tokens) în loc de parolă.

## 5. Configurarea (`.env`)

```bash
cd ~/mech/Mech-App-Beckend/deploy
cp .env.example .env
nano .env
```

Completează fiecare linie. Pentru fiecare secret generează o valoare nouă cu:

```bash
openssl rand -base64 48
```

| Variabilă | Ce pui |
|---|---|
| `SITE_ADDRESS` | domeniul de la pasul 2, fără `https://` |
| `MYSQL_ROOT_PASSWORD`, `DB_PASSWORD` | două valori generate, diferite |
| `JWT_SECRET` | o valoare generată. Dacă o schimbi mai târziu, toată lumea e delogată. |
| `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD` | contul tău de admin, parola de minim 12 caractere |
| `ADMIN_API_KEY` | lasă gol |

Fișierul `.env` rămâne doar pe server. Este în `.gitignore`, deci nu ajunge pe GitHub.

## 6. Pornirea

```bash
cd ~/mech/Mech-App-Beckend/deploy
docker compose up -d --build
docker compose logs -f backend
```

Prima compilare durează câteva minute. Backend-ul e gata când apare `Started MechAppApplication`. Ieși din loguri cu Ctrl+C.

Deschide `https://<domeniul tău>` și loghează-te cu adminul din `.env`. După primul login poți goli cele două linii `BOOTSTRAP_ADMIN_*`: contul rămâne în baza de date.

## 7. Mutarea datelor existente (opțional)

Pe calculatorul tău, exportă baza locală (cere parola MySQL locală):

```
mysqldump -uroot -p --single-transaction --no-tablespaces merch > merch.sql
```

Copiază fișierul pe server:

```
scp merch.sql mech@<IP-ul VPS-ului>:~/mech/
```

Pe server, importă-l și repornește backend-ul:

```bash
cd ~/mech/Mech-App-Beckend/deploy
docker compose exec -T db sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" merch' < ~/mech/merch.sql
docker compose restart backend
rm ~/mech/merch.sql
```

Contul vechi `admin@mech.local` cu parola `Admin123!`, care era afișată pe pagina de login, este blocat automat în producție dacă există alt admin, cum e cel din `.env`.

## 8. Backup zilnic

```bash
chmod +x ~/mech/Mech-App-Beckend/deploy/backup.sh
mkdir -p ~/mech/backups
crontab -e
```

În `crontab -e`, adaugă linia:

```
30 3 * * * /home/mech/mech/Mech-App-Beckend/deploy/backup.sh >> /home/mech/mech/backups/backup.log 2>&1
```

Backup-ul rulează în fiecare noapte la 03:30 și păstrează ultimele 14 zile în `~/mech/backups`. Copiază-le din când în când și în altă parte, de exemplu cu `scp` pe calculatorul tău: dacă serverul se pierde, se pierd și backup-urile de pe el.

Restaurarea unui backup:

```bash
gunzip -c ~/mech/backups/merch-AAAA-LL-ZZ-HHMM.sql.gz | docker compose exec -T db sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" merch'
```

## 9. Actualizarea după modificări în cod

```bash
cd ~/mech/Mech-App-Beckend && git pull
cd ~/mech/Mech-Project && git pull
cd ~/mech/Mech-App-Beckend/deploy && docker compose up -d --build
```

## Comenzi utile

| Ce vrei | Comanda (din `deploy/`) |
|---|---|
| starea containerelor | `docker compose ps` |
| logurile backend-ului | `docker compose logs -f --tail=200 backend` |
| repornirea backend-ului | `docker compose restart backend` |
| oprirea tuturor containerelor (datele rămân) | `docker compose down` |

Nu rula `docker compose down -v`: opțiunea `-v` șterge volumele, adică baza de date și fișierele.
