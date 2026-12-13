# Experimente: Cum diferă varianta A (`pattern`) de varianta B (`antipattern`)

In cadrul ambelor proiecte, au fost conduse experimente pentru a evalua diferentele intre cele doua implementari ceea ce tine de performanta si de usurinta de a face modificari. Experimentele au fost conduse pe un branch separat, pornind de la `main`, pentru a nu afecta codul original.

## Experimentul 1: Cum difera varianta A de varianta B in ceea ce priveste performanta?

Ambele variante au fost testate cu `PerformanceComparison`, din modulul `tests`, care execută aceleași operații pe fiecare variantă și măsoară timpul mediu pe operație. Au fost măsurate două operații:
 * Extragerea (`WITHDRAWAL`), care include verificarea limitei zilnice și a fraudei.
 * Citirea istoricului unui cont (`getHistory`).

Fiecare operație a fost măsurată într-o bancă în care existau deja 100, 1.000, 10.000 sau 50.000 de tranzacții, toate pe un alt cont decât cel măsurat. Pentru fiecare dimensiune s-a făcut o rulare de încălzire, care nu se ia în calcul, apoi 7 runde a câte 200 de operații, din care s-a păstrat mediana.

### Rezultate

Timpii sunt în microsecunde pe operație (mai mic înseamnă mai rapid) și provin dintr-o singură rulare a testului, pe codul final al ambelor variante.

| Operație | Tranzacții existente | Varianta A (`pattern`) | Varianta B (`antipattern`) |
|---|---|---|---|
| **Extragere** | 100 | 22,6 | 12,4 |
| | 1.000 | 10,6 | 8,9 |
| | 10.000 | 11,3 | 6,0 |
| | 50.000 | 5,4 | 4,6 |
| **Istoric** | 100 | 3,1 | 2,1 |
| | 1.000 | 1,9 | 1,6 |
| | 10.000 | 0,6 | 0,4 |
| | 50.000 | 0,6 | 0,7 |

### Concluzii

- Varianta B a fost puțin mai rapidă în 7 din cele 8 măsurători, dar diferența este de cel mult aproximativ 10 microsecunde pe operație, adică nesemnificativă în practică pentru această aplicație.
- Niciuna dintre variante nu încetinește pe măsură ce numărul de tranzacții ale altor conturi crește.

### Limitări

- Este un test simplu de timp, rulat pe un singur calculator; diferențele de câteva microsecunde nu sunt concludente.
- Valorile se compară pe rând, între variante, nu pe coloană. Timpii par să scadă pe măsură ce banca crește, cel mai probabil pentru că Java optimizează codul pe parcursul rulării.
- Au fost măsurate doar două operații, fără acces concurent.

### Reproducere

Din rădăcina proiectului (testul nu este inclus în `mvn test`):

```
mvn test -pl tests -am "-Dtest=PerformanceComparison" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## Experimentul 2: Cum difera varianta A de varianta B in ceea ce priveste usurinta de modificare a codului?

Aceleași trei modificări au fost făcute separat, pornind de la `main`, în ambele variante. Modificările nu fac parte din `main`; sunt păstrate aici ca fișiere `.patch`. Testele comune trec pentru fiecare modificare, în ambele variante.

Asupra logicii codului, s-au aplicat 3 modificari, care sunt independente una de alta. Fiecare modificare a fost făcută în cele două variante, `pattern` și `antipattern`.
 * Modificarea 1: Adăugarea unui nou tip de tranzacție, `PAYMENT`, cu comision fix 1,00.
 * Modificarea 2: Adăugarea unei reguli noi: cel mult 10 ieșiri pe zi.
 * Modificarea 3: Adăugarea unei noi monede: GBP.

Rezultatele pentru fiecare modificare se regasesc in urmatorul tabel:

| Modificare                                                  | Măsurătoare                         | Varianta A (`pattern`) | Varianta B (`antipattern`) |
|-------------------------------------------------------------|-------------------------------------|---|---|
| **1.** Tip nou de tranzacție: `PAYMENT` (comision fix 1,00) | Fișiere existente modificate        | 4 | 2 |
|                                                             | Fișiere noi                         | 1 | 0 |
|                                                             | Locuri modificate în codul existent | 5 | 11 |
|                                                             | Linii adăugate / șterse             | 65 / 2 | 12 / 6 |
| **2.** Regulă nouă: cel mult 10 ieșiri pe zi                | Fișiere existente modificate        | 2 | 1 |
|                                                             | Fișiere noi                         | 1 | 0 |
|                                                             | Locuri modificate în codul existent | 3 | 2 |
|                                                             | Linii adăugate / șterse             | 28 / 2 | 11 / 0 |
| **3.** Monedă nouă: GBP                                     | Fișiere existente modificate        | 3 | 2 |
|                                                             | Fișiere noi                         | 0 | 0 |
|                                                             | Locuri modificate în codul existent | 4 | 4 |
|                                                             | Linii adăugate / șterse             | 6 / 4 | 4 / 3 |

Un „loc" este un bloc separat de linii modificate (`git diff -U0`). Testele nu sunt numărate.

## Cât ajută compilatorul (modificarea A)

După adăugarea constantei `PAYMENT` au fost reparate doar locurile semnalate de compilator, apoi s-au rulat testele comune:

| | Varianta A | Varianta B |
|---|---|---|
| Locuri semnalate de compilator | 1 (`TransactionHandlerFactory`) | 2 (`currencyMatches`, `fee`) |
| Locuri nesemnalate în logica băncii | 0 | 5 |
| Teste picate (din 82) | 0 | 7 |

Meniul din consolă nu este inclus aici; în ambele variante, compilatorul nu semnalează opțiunea lipsă.

## Limitari in testare

- Modificările au fost alese și scrise de aceeași persoană, nu de mai mulți programatori independenți.
- Sunt doar trei modificări; rezultatele depind de alegerea lor.
- `PaymentHandler` repetă o parte din `WithdrawalHandler`, ceea ce crește numărul de linii din varianta A.

## Reproducere

Din rădăcina proiectului, pe un branch separat:

```
git apply experiments/ease-of-change/A-payment.patch
mvn test
```
