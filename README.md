# Ellie

Jednoduchá Android aplikace (primárně Samsung Galaxy) pro zapisování:
🍼 lahvička · 💩 hovínko · 🌡️ teplota.

## Co umí
- Dole 3 ikonky. Klepnutí → napíšeš záznam → po „Uložit“ (nebo Hotovo na klávesnici) se přidá řádek s časem (24 h, např. 18:05).
- Seznam se dá scrollovat, dny jsou oddělené větším nadpisem („Dnes · Neděle 13. 12.“). Po půlnoci se nový den objeví hned.
- Dlouhé podržení záznamu → Upravit / Smazat.
- Ikonka ⓘ nahoře → verze, ruční kontrola aktualizace, hlášení chyby (verze, telefon, Android, poslední pád) – tlačítko Zkopírovat.
- Aktualizace: při spuštění se Ellie podívá na GitHub Releases tohoto repa. Když je novější verze, nabídne „Aktualizovat“, stáhne ji sama a systém se jen zeptá na potvrzení.
- Data jsou jen v telefonu (nikam se neodesílají).

## Zabezpečení (stejně jako Grafář / Receptář)
- Podpisový klíč **není v repozitáři**. Je v GitHub secrets: `KEYSTORE_B64`, `KEYSTORE_PASS`, `KEY_ALIAS` (`ellie`).
- Bez klíče se z `main` nic nevydá (sestavení skončí chybou).
- Aktualizace se stahují jen z `https://github.com/Darkwest21/El/releases/download/`, APK se uloží do soukromé složky aplikace, předá se instalátoru Androidu a hned se smaže.
- Android novou verzi nainstaluje jen tehdy, když je podepsaná stejným klíčem.

## Instalace do telefonu (poprvé)
1. V telefonu otevři https://github.com/Darkwest21/El/releases/latest a stáhni `ellie.apk`.
2. Otevři stažený soubor. Samsung se zeptá na povolení instalace z prohlížeče (Chrome / Samsung Internet) → povolit.
3. Nainstalovat. Další verze už si Ellie stáhne sama (poprvé si řekne o povolení „Instalovat neznámé aplikace“ pro Ellie).

## Vývoj
- Java, bez knihoven navíc (jen Android). Sestavuje GitHub Actions (`.github/workflows/android.yml`).
- Číslo verze = jedno celé číslo všude (appka, GitHub, Android), bere se z čísla běhu GitHub Actions. Nikdy 1.0.N.
