# Verification log – flag literature links (2026-12-20)

Method: `curl -sS -L -o /dev/null -w '%{http_code} %{url_effective}' -A 'Mozilla/5.0' --max-time 20/30 <url>`;
for DOIs, also `curl -sI https://doi.org/<doi>` (302 + Location) and CSL-JSON metadata via `Accept: application/vnd.citationstyles.csl+json`.

## DOI links
| Link | doi.org | Final status / URL | Metadata (CSL-JSON / Crossref) | Match |
|---|---|---|---|---|
| https://doi.org/10.1016/j.resuscitation.2025.110752 | 302 → linkinghub.elsevier.com/…/S0300957225002643 | 200 linkinghub.elsevier.com | "European Resuscitation Council Guidelines 2025 First Aid", Resuscitation 215:110752, 2025-10, Djärv et al. | ✔ |
| https://doi.org/10.1016/j.resuscitation.2025.110753 | 302 → …/S0300957225002655 | 200 | "ERC Guidelines 2025 Special Circumstances in Resuscitation", Resuscitation 215:110753, 2025-10 | ✔ |
| https://doi.org/10.1016/j.resuscitation.2025.110771 | 302 → …/S0300957225002837 | 200 | "ERC Guidelines 2025 Adult Basic Life Support", Resuscitation 215:110771, 2025-10 | ✔ |
| https://doi.org/10.1093/eurheartj/ehae178 | 302 → academic.oup.com/eurheartj/article/45/38/3912/7741010 | **403 (OUP bot block)** | "2024 ESC Guidelines for the management of elevated blood pressure and hypertension", Eur Heart J 45:3912–4018, 2024 | ✔ (accepted: resolves + metadata match) |
| https://doi.org/10.1016/s0196-0644(89)80515-3 | 302 → …/S0196064489805153 | 200 | "Hypoxic hazards of traditional paper bag rebreathing in hyperventilating patients", Ann Emerg Med 18:622–628, 1989-06; PubMed esummary PMID 2499228 confirms | ✔ |
| https://doi.org/10.1007/s00115-020-01036-2 | 302 → link.springer.com | 200 | "S2k-Leitlinie: Status Epilepticus im Erwachsenenalter", Nervenarzt 92:1002–1030, 2021, Rosenow et al. | ✔ |
| https://doi.org/10.7759/cureus.84289 | 302 → cureus.com/articles/364965-… | **403 (Cureus bot block)** | "First Aid Treatment of Jellyfish Stings: A Systematic Review", Cureus 2025-05, Pek, Lim, Ong, Djarv, Douma… | ✔ (accepted). Open alternative: https://pmc.ncbi.nlm.nih.gov/articles/PMC12169498/ (eutils confirms DOI/PMID 40525026; PMC serves a reCAPTCHA to curl) |
| https://doi.org/10.3390/toxins9070215 | 302 → mdpi.com/2072-6651/9/7/215 | 200 | "Evaluation of Cyanea capillata Sting Management Protocols…", Toxins 9(7):215, 2017, Doyle et al. | ✔ |
| https://doi.org/10.1002/14651858.CD009688.pub3 | 302 → doi.wiley.com → cochranelibrary.com | **403 (Wiley) / 412 (Cochrane Library cookie check)** | "Interventions for the symptoms and signs resulting from jellyfish stings", CDSR 2023-06-05, McGee et al. | ✔ (accepted). Open alternative: https://pmc.ncbi.nlm.nih.gov/articles/PMC10240560/ (PMID 37272501) |
| https://doi.org/10.1007/s10049-021-00886-w | 302 → link.springer.com | 200 | "Erste Hilfe", Notfall + Rettungsmedizin 24:577–602, 2021, Zideman et al. | ✔ |
| https://doi.org/10.1007/s10049-015-0093-x | 302 → link.springer.com | 200 | "Erste Hilfe", Notfall + Rettungsmedizin 18:1003–1015, 2015, Zideman et al. | ✔ |
| https://doi.org/10.3390/ijerph19010501 | 302 → mdpi.com/1660-4601/19/1/501 | 200 | "Accidental Hypothermia: 2021 Update", IJERPH 19:501, 2022, Paal et al. | ✔ |

## Other links
| Link | Status / final URL | Content check |
|---|---|---|
| https://www.erc.edu/science-research/guidelines/guidelines-2025/guidelines-2025-english | 200 (cprguidelines.eu redirects here) | Title "Guidelines 2025 - English"; links to all Resuscitation 2025 articles incl. First Aid (pii S0300957225002643) and the layperson book |
| https://www.erc.edu/media/p5ymaeej/gl2025_layperson_book_ipdf-v11-e.pdf | 200 application/pdf (17 MB) | Cover "The ERC Guidelines 2025 on Resuscitation for Everyone" (lay brochure, contains Adult BLS chapter). Note: media path is versioned (v11); may change on updates – the guidelines page above is the stable fallback |
| https://www.escardio.org/guidelines/clinical-practice-guidelines/all-esc-practice-guidelines/elevated-blood-pressure-and-hypertension/ | 200 | Title "2024 Elevated Blood Pressure and Hypertension"; references ehae178 |
| https://www.msdmanuals.com/de/profi/lungenkrankheiten/symptome-von-lungenerkrankungen/hyperventilationssyndrom | 200 | Title "Hyperventilationssyndrom - Pneumologie - MSD Manual Profi-Ausgabe"; datePublished 2025-11-01, dateModified 2026-02-12 (URL found via MSD German sitemap) |
| https://register.awmf.org/de/leitlinien/detail/030-079 | 200 | **Caveat:** register.awmf.org sits behind an Anubis bot challenge; curl gets 200 with the challenge page (a nonexistent number 999-999 also yields 200), so the page content could not be read automatically. URL pattern is AWMF's canonical detail page; number ↔ guideline confirmed via Crossref/DGN (Rosenow 2021 = AWMF 030-079 per citation) |
| https://register.awmf.org/de/leitlinien/detail/006-128 | 200 | Same Anubis caveat. Web search of AWMF assets confirms 006-128 = S2k "Behandlung thermischer Verletzungen im Kindesalter (Verbrennung, Verbrühung)", V. 3.0, 12.08.2024 |
| https://register.awmf.org/de/leitlinien/detail/044-001 | 200 | Same Anubis caveat. AWMF assets confirm 044-001 = S2k "Behandlung thermischer Verletzungen des Erwachsenen" (current PDF 044-001l_…_2025-11.pdf) |

## Rejected
- https://pubmed.ncbi.nlm.nih.gov/2499228/ → HTTP 203 (bot challenge) for all user agents tried; not included (PMID verified via E-utilities instead; DOI used).
- https://academic.oup.com/eurheartj/article/45/38/3912/7741010 → 403 (only via DOI).
- https://www.cochranelibrary.com/cdsr/doi/10.1002/14651858.CD009688.pub3/full → 412.
- AWMF PDF asset URLs → also Anubis challenge (HTML served instead of PDF); not included.

## Manuelle Browser-Prüfung (2026-12-20)

AWMF-Registerseiten im IDE-Browser geöffnet (Bot-Schutz passiert), Titel bestätigt:
- 006-128: S2k-Leitlinie Behandlung thermischer Verletzungen im Kindesalter (Verbrennung, Verbrühung)
- 044-001: S2k-Leitlinie Behandlung von thermischen Verletzungen bei Erwachsenen
- 030-079: S2k-Leitlinie Status epilepticus im Erwachsenenalter
