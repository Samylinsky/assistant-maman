#!/usr/bin/env python3
"""Test minimal des candidats HLS HTTPS; ne télécharge aucune vidéo."""
import concurrent.futures
import json
import pathlib
import ssl
import urllib.error
import urllib.parse
import urllib.request
import http.client
from datetime import datetime, timezone

ROOT = pathlib.Path(__file__).resolve().parent
CAT = json.loads((ROOT.parent.parent / "app/src/main/assets/catalogue.json").read_text(encoding="utf-8"))
# Aucun redirect automatique, pour éviter les pages publicitaires et les changements d'hôte.
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def check(item):
    channel, url = item
    result = {"id": channel["id"], "nom": channel["nom_fr"], "url": url,
              "manifeste_hls": False, "lecture_audio_video": "non_testee",
              "sans_publicite": "non_verifie", "droits_integration": "non_verifies"}
    parts = urllib.parse.urlsplit(url)
    if parts.scheme != "https" or parts.username or parts.password:
        result["etat"] = "refuse_non_https"
        return result
    try:
        opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=ssl.create_default_context()))
        req = urllib.request.Request(url, headers={"User-Agent": "AssistantMamanFluxCheck/1.0", "Accept": "application/vnd.apple.mpegurl,application/x-mpegURL,text/plain"})
        with opener.open(req,timeout=12) as response:
            result["http"] = response.status
            data = response.read(4096)
            text = data.decode("utf-8", errors="replace").lstrip("\ufeff\r\n ")
            result["manifeste_hls"] = text.startswith("#EXTM3U") and "#EXT-X-" in text
            result["etat"] = "manifeste_hls_detecte" if result["manifeste_hls"] else "reponse_non_hls"
    except urllib.error.HTTPError as e:
        result["etat"] = "erreur_http_ou_redirection"
        result["http"] = e.code
    except (urllib.error.URLError, OSError, ValueError, http.client.HTTPException) as e:
        result["etat"] = "non_accessible"
        result["erreur"] = type(e).__name__
    return result

def main():
    entries = [(c, s["url"]) for c in CAT["chaines"] for s in c["sources"] if s["type"] == "hls_candidat_https"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        results = list(pool.map(check, entries))
    report = {"date_utc": datetime.now(timezone.utc).isoformat(), "note": "Un manifeste valide ne confirme pas la lecture, les droits ou l’absence de publicité. Une chaîne n'est jamais activée automatiquement.", "resultats": results}
    (ROOT / "rapport-flux.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    for r in results:
        print(r["nom"], "-", r["etat"])
    print("rapport-flux.json enregistré. Test réel audio/vidéo et vérification manuelle obligatoires.")

if __name__ == "__main__":
    main()
