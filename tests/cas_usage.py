"""Tests bout en bout des cas d'usage Jangalma contre la gateway locale (http://localhost:8080).
Prérequis : la stack locale tourne (voir README). Lancer : python3 tests/cas_usage.py
Lecture seule des secrets : le mot de passe admin est lu depuis backend-ci/.env, jamais affiché.
Chaque exécution crée des données de test uniques (suffixe horodaté)."""
import json, os, sys, time, uuid, urllib.request, urllib.error

BASE = os.environ.get("API", "http://localhost:8080/api/v1")
ENV = os.environ.get("ENV_FILE", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".env"))
RESULTATS = []

def lire_env():
    env = {}
    for ligne in open(ENV, encoding="utf-8"):
        if "=" in ligne and not ligne.lstrip().startswith("#"):
            k, v = ligne.rstrip("\n").split("=", 1)
            env[k.strip()] = v.strip().strip("'\"")
    return env

def req(methode, chemin, corps=None, token=None, brut=None, entetes=None):
    url = BASE + chemin
    h = {"Accept": "application/json"}
    data = None
    if brut is not None:
        data = brut[0]; h.update(brut[1])
    elif corps is not None:
        data = json.dumps(corps).encode(); h["Content-Type"] = "application/json"
    if token: h["Authorization"] = "Bearer " + token
    if entetes: h.update(entetes)
    r = urllib.request.Request(url, data=data, method=methode, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=30) as resp:
            raw = resp.read()
            try: return resp.status, json.loads(raw) if raw else None
            except Exception: return resp.status, raw
    except urllib.error.HTTPError as e:
        raw = e.read()
        try: return e.code, json.loads(raw)
        except Exception: return e.code, raw.decode("utf-8", "replace")

def verifier(nom, ok, detail=""):
    RESULTATS.append((nom, bool(ok), detail))
    print(("PASS " if ok else "FAIL ") + nom + (("  -- " + str(detail)[:200]) if detail and not ok else ""))

def multipart(champs, fichier_nom, contenu):
    frontiere = uuid.uuid4().hex
    corps = b""
    for k, v in champs.items():
        corps += f"--{frontiere}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode()
    corps += (f"--{frontiere}\r\nContent-Disposition: form-data; name=\"fichier\"; filename=\"{fichier_nom}\"\r\n"
              f"Content-Type: application/pdf\r\n\r\n").encode() + contenu + f"\r\n--{frontiere}--\r\n".encode()
    return corps, {"Content-Type": f"multipart/form-data; boundary={frontiere}"}

def connexion(email, mdp):
    s, b = req("POST", "/auth/login", {"email": email, "motDePasse": mdp})
    return (b or {}).get("accessToken") if s == 200 else None

PDF = b"%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"
SUF = time.strftime("%H%M%S") + uuid.uuid4().hex[:4]
env = lire_env()
ADMIN = connexion(env["BOOTSTRAP_ADMIN_EMAIL"], env["BOOTSTRAP_ADMIN_PASSWORD"])
verifier("0. admin initial connecté", ADMIN, "login refusé")

# ---------- Structure pédagogique (admin) ----------
s, u = req("POST", "/ufrs", {"nom": f"UFR Test {SUF}"}, ADMIN); verifier("A1 admin crée une UFR", s == 201, (s, u))
UFR = u["id"] if s == 201 else None
s, f = req("POST", "/filieres", {"nom": f"Parcours Info {SUF}", "ufrId": UFR, "description": "t"}, ADMIN)
verifier("A2 admin crée une filière (parcours)", s == 201, (s, f)); FIL = f.get("id")
s, n = req("POST", "/niveaux", {"code": f"L{SUF[-2:]}", "libelle": f"Licence {SUF[-2:]}"}, ADMIN)
verifier("A3 admin crée un niveau", s == 201, (s, n)); NIV = n.get("id")
s, c1 = req("POST", "/cours", {"nom": f"Algo {SUF}", "filiereId": FIL, "niveauId": NIV, "volumeHoraire": 30}, ADMIN)
verifier("A4 admin crée une matière (module)", s == 201, (s, c1)); C1 = c1.get("id")
s, c2 = req("POST", "/cours", {"nom": f"BD {SUF}", "filiereId": FIL, "niveauId": NIV, "volumeHoraire": 20}, ADMIN)
C2 = c2.get("id")

# ---------- Étudiant : inscription ----------
mail_et = f"etudiant.{SUF}@uadb.edu.sn"
s, b = req("POST", "/auth/inscription", {"nom": "Diallo", "prenom": "Awa", "email": mail_et, "motDePasse": "motdepasse1",
          "role": "ETUDIANT", "codePermanent": f"CP{SUF}", "filiereId": FIL, "niveauId": NIV})
verifier("B1 étudiant crée son compte (inscription libre @uadb.edu.sn)", s == 201 and b and b.get("accessToken"), (s, b))
ET = (b or {}).get("accessToken")
_s, _me = req("GET", "/utilisateurs/me", token=ET)
UID = (_me or {}).get("id", 0)
s, b = req("POST", "/auth/inscription", {"nom": "X", "prenom": "Y", "email": "gmail.user@gmail.com", "motDePasse": "motdepasse1", "role": "ETUDIANT", "codePermanent": "Z"})
verifier("B2 inscription hors domaine UADB refusée", s >= 400, (s, b))
s, b = req("POST", "/auth/inscription", {"nom": "X", "prenom": "Y", "email": mail_et, "motDePasse": "motdepasse1", "role": "ETUDIANT", "codePermanent": "Z"})
verifier("B3 email déjà utilisé refusé", s >= 400, (s, b))

# ---------- Ressources : dépôt / validation / téléchargement / filtres ----------
s, b = req("POST", "/ressources", brut=multipart({"titre": f"Sujet examen {SUF}", "type": "sujet", "coursId": str(C1), "auteurId": str(UID)}, "sujet.pdf", PDF), token=ET)
verifier("C1 étudiant dépose un PDF (en attente)", s in (200, 201), (s, b)); RES = (b or {}).get("id")
s, b = req("POST", "/ressources", brut=multipart({"titre": f"Cours {SUF}", "type": "cours", "coursId": str(C2), "auteurId": str(UID)}, "cours.pdf", PDF), token=ET)
RES2 = (b or {}).get("id")
s, b = req("GET", "/ressources/admin/en-attente", token=ET)
verifier("C2 étudiant ne voit pas la file de validation", s == 403, (s, b))
s, b = req("GET", "/ressources/admin/en-attente", token=ADMIN)
ids = [r["id"] for r in (b or [])] if s == 200 else []
verifier("C3 admin voit les dépôts en attente", RES in ids, (s, b))
s, b = req("PUT", f"/ressources/admin/{RES}/valider?validateurId=1", token=ADMIN)
verifier("C4 admin valide une ressource", s == 200, (s, b))
s, b = req("PUT", f"/ressources/admin/{RES2}/rejeter?validateurId=1&motif=Doublon", token=ADMIN)
verifier("C5 admin rejette une ressource avec motif", s == 200, (s, b))
s, b = req("GET", f"/ressources/{RES}", token=ET)
verifier("C6 étudiant consulte la ressource validée", s == 200 and b.get("statutPublication") == "PUBLIEE", (s, b))
s, b = req("GET", f"/ressources/{RES}/fichier", token=ET)
verifier("C7 étudiant télécharge le PDF", s == 200 and (isinstance(b, bytes) and b.startswith(b"%PDF")), (s, str(b)[:80]))
s, b = req("GET", "/ressources?size=100", token=ET)
publiees = [r["id"] for r in (b or {}).get("content", [])] if s == 200 else []
verifier("C8 liste des ressources publiées : valide visible, rejetée absente", RES in publiees and RES2 not in publiees, (s, publiees))
s, b = req("GET", f"/ressources/cours/{C1}", token=ET)
verifier("C9 filtre par matière côté API (ressources d'un cours)", s == 200, (s, b))

mail_et2 = f"etudiant2.{SUF}@uadb.edu.sn"
s, b = req("POST", "/auth/inscription", {"nom": "Ba", "prenom": "Cheikh", "email": mail_et2, "motDePasse": "motdepasse1", "role": "ETUDIANT", "codePermanent": f"CP2{SUF}"})
ET2 = (b or {}).get("accessToken")
verifier("B4 second étudiant inscrit (client de réservation)", s == 201 and ET2, (s, b))

# ---------- Tuteurs : annuaire, disponibilités, avis, réservation ----------
TU_EMAIL = f"enseignant.{SUF}@uadb.edu.sn"
s, b = req("POST", "/auth/inscription", {"nom": "Ndiaye", "prenom": "Moussa", "email": TU_EMAIL, "motDePasse": "motdepasse1", "role": "ENSEIGNANT"})
verifier("D1 enseignant crée son compte", s == 201, (s, b))
# candidature d'un étudiant pour devenir tuteur
s, b = req("POST", "/tutorat/candidature", {"description": "Je maîtrise l'algo", "motivation": "Aider les L1", "coursIds": [C1, C2]}, ET)
verifier("E1 étudiant demande à passer tuteur (plusieurs matières)", s == 201, (s, b)); CAND = (b or {}).get("id")
s, b = req("POST", "/tutorat/candidature", {"description": "x", "motivation": "y", "coursIds": [C1]}, ET)
verifier("E2 doublon de candidature refusé", s >= 400, (s, b))
s, b = req("PUT", f"/admin/candidatures-tuteurs/{CAND}/approuver", token=ADMIN)
verifier("E3 admin approuve la candidature", s == 200, (s, b))
ET = connexion(mail_et, "motdepasse1")  # nouveau jeton avec le rôle TUTEUR
s, b = req("GET", "/utilisateurs/me", token=ET)
verifier("E4 le rôle TUTEUR est actif après reconnexion", s == 200 and "TUTEUR" in (b or {}).get("roles", []), (s, b))
s, prof = req("GET", "/matching/tuteurs/moi", token=ET)
verifier("E5 profil tuteur créé avec ses matières", s == 200 and set(prof.get("coursIds", [])) == {C1, C2}, (s, prof))
TUT = prof.get("id") if s == 200 else None
s, b = req("POST", "/matching/tuteurs/moi/disponibilites", {"jour": "MONDAY", "heureDebut": "10:00", "heureFin": "12:00", "disponible": True}, ET)
verifier("F1 tuteur ajoute une disponibilité", s in (200, 201), (s, b)); DISPO = (b or {}).get("id")
s, b = req("GET", f"/matching/tuteurs/{TUT}/disponibilites", token=ET2)
verifier("F2 étudiant voit les disponibilités d'un tuteur donné", s == 200 and any(d.get("id") == DISPO for d in (b or [])), (s, b))
s, b = req("GET", "/matching/tuteurs?size=50", token=ET2)
verifier("F3 étudiant consulte la liste des tuteurs", s == 200 and any(t.get("id") == TUT for t in (b or {}).get("content", [])), (s, b))
s, b = req("GET", f"/matching/tuteurs/{TUT}/avis", token=ET2)
verifier("F4 étudiant peut consulter les avis d'un tuteur", s == 200, (s, b))

# Étudiant réserve un créneau : prochain lundi à 10h
import datetime
d = datetime.date.today()
prochain = d + datetime.timedelta(days=(0 - d.weekday()) % 7 or 7)
s, b = req("POST", "/matching/seances", {"tuteurId": TUT, "coursId": C1, "dateSeance": prochain.isoformat(), "heureDebut": "10:00", "heureFin": "11:00", "mode": "DISTANCIEL", "motif": "Aide TD"}, ET2)
verifier("G1 étudiant demande un créneau disponible", False if False else s == 201, (s, b))
s2, b2 = req("POST", "/matching/seances", {"tuteurId": TUT, "coursId": C1, "dateSeance": prochain.isoformat(), "heureDebut": "15:00", "heureFin": "16:00", "mode": "DISTANCIEL"}, ET2)
verifier("G2 créneau hors disponibilité refusé", s2 >= 400, (s2, b2))
SEANCE = (b or {}).get("id") if s == 201 else None

# Étudiant "pas tuteur" : le tuteur seul gère ses séances
s, b = req("GET", "/matching/seances/mes-seances-tuteur", token=ET)
verifier("G3 tuteur voit les demandes reçues", s == 200 and any(x.get("id") == SEANCE for x in (b or [])), (s, b))
s, b = req("PUT", f"/matching/seances/{SEANCE}/accepter", token=ET)
verifier("G4 tuteur accepte la demande", s == 200 and b.get("statut") == "CONFIRMEE", (s, b))
# La règle métier interdit de terminer une séance avant son heure de fin : on recule la date
# de la séance de test dans la base locale (donnée de test uniquement).
import subprocess
subprocess.run(["docker", "exec", "uadb-mysql", "sh", "-c",
    f'mysql -uroot -p"{env["MYSQL_ROOT_PASSWORD"]}" matching_db -e "UPDATE matching_seances SET date_seance = CURDATE() - INTERVAL 1 DAY WHERE id = {SEANCE}"'],
    check=False, capture_output=True)
s, b = req("PUT", f"/matching/seances/{SEANCE}/terminer", token=ET)
verifier("G5 tuteur marque la séance terminée", s == 200, (s, b))
s, b = req("POST", f"/matching/seances/{SEANCE}/avis", {"note": 4, "commentaire": "Très clair"}, ET2)
verifier("G6 étudiant laisse un avis après la séance", s in (200, 201), (s, b))

# Refus : deuxième demande refusée par le tuteur
s, b = req("POST", "/matching/seances", {"tuteurId": TUT, "coursId": C2, "dateSeance": prochain.isoformat(), "heureDebut": "11:00", "heureFin": "11:30", "mode": "DISTANCIEL"}, ET2)
S2 = (b or {}).get("id")
s, b = req("PUT", f"/matching/seances/{S2}/refuser", {"motif": "Indisponible"}, ET)
verifier("G7 tuteur refuse une demande (avec motif)", s == 200 and b.get("statut") == "REFUSEE", (s, b))

# ---------- Inscription directe comme tuteur (validation admin) ----------
TU2 = f"tuteur.direct.{SUF}@uadb.edu.sn"
s, b = req("POST", "/auth/inscription", {"nom": "Sow", "prenom": "Ibou", "email": TU2, "motDePasse": "motdepasse1", "role": "ENSEIGNANT",
          "candidatureTuteur": {"description": "Prof d'info", "motivation": "Transmettre", "coursIds": [C1]}})
verifier("H1 inscription directe comme tuteur : compte en attente (pas de connexion immédiate)", s == 202 and not (b or {}).get("accessToken"), (s, b))
verifier("H2 connexion impossible tant que non validé", connexion(TU2, "motdepasse1") is None)
s, b = req("GET", "/admin/candidatures-tuteurs/en-attente", token=ADMIN)
pend = [c for c in (b or []) if isinstance(c, dict) and c.get("email") == TU2]
verifier("H3 la demande apparaît dans la file admin", len(pend) == 1, (s, b))
if pend:
    s, b = req("PUT", f"/admin/candidatures-tuteurs/{pend[0]['id']}/approuver", token=ADMIN)
    verifier("H4 admin valide le tuteur", s == 200, (s, b))
    verifier("H5 le tuteur validé peut se connecter", connexion(TU2, "motdepasse1") is not None)

# ---------- Admin : CRUD utilisateurs ----------
mail_crud = f"crud.{SUF}@uadb.edu.sn"
s, b = req("POST", "/admin/utilisateurs", {"nom": "Test", "prenom": "Crud", "email": mail_crud, "motDePasse": "motdepasse1", "roles": ["ETUDIANT"], "codePermanent": f"CRUD{SUF}"}, ADMIN)
verifier("I1 admin crée un utilisateur", s == 201, (s, b)); CRUD = (b or {}).get("id")
s, b = req("PUT", f"/admin/utilisateurs/{CRUD}", {"nom": "Modifie", "prenom": "Crud", "email": mail_crud, "telephone": "770000000", "statut": "ACTIF"}, ADMIN)
verifier("I2 admin modifie un utilisateur", s == 200 and (b or {}).get("nom") == "Modifie", (s, b))
s, b = req("PUT", f"/admin/utilisateurs/{CRUD}", {"nom": "Modifie", "prenom": "Crud", "email": mail_crud, "telephone": None, "statut": "SUSPENDU"}, ADMIN)
verifier("I3 admin suspend un compte (connexion bloquée)", s == 200 and connexion(mail_crud, "motdepasse1") is None, (s, b))
s, b = req("DELETE", f"/admin/utilisateurs/{CRUD}", token=ADMIN)
verifier("I4 admin supprime un utilisateur", s in (200, 204), (s, b))
s, b = req("DELETE", "/admin/utilisateurs/1", token=ADMIN)
verifier("I5 l'admin ne peut pas se supprimer lui-même", s >= 400, (s, b))
s, b = req("GET", "/admin/utilisateurs?taille=100", token=ET)
verifier("I6 un étudiant n'accède pas à l'admin", s == 403, (s, b))

# ---------- Admin : structure (UFR, filière, niveau, matière) : suppression/édition ----------
s, b = req("PUT", f"/ufrs/{UFR}", {"nom": f"UFR Renommée {SUF}"}, ADMIN)
verifier("J1 admin modifie une UFR", s == 200, (s, b))
s, b = req("PUT", f"/cours/{C2}", {"nom": f"BD2 {SUF}", "filiereId": FIL, "niveauId": NIV, "volumeHoraire": 25}, ADMIN)
verifier("J2 admin modifie une matière", s == 200, (s, b))

n_ok = sum(1 for _, ok, _ in RESULTATS if ok)
print(f"\n{n_ok}/{len(RESULTATS)} cas validés")
json.dump([{"cas": n, "ok": ok, "detail": str(d)[:300]} for n, ok, d in RESULTATS],
          open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "resultats.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
sys.exit(0 if n_ok == len(RESULTATS) else 1)
