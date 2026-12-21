# Food-safety source: pasteurisation time/temperature tables

## 1. Citation

Independently re-checked against the PDF on 2026-12-20: 180 cells compared, 0 corrected. (Table 2: all 30 rows x 6.5-log and 7-log = 60; Tables 3 and 4: 1% and 12% fat columns, 30 rows each = 120; all °C and seconds values and the derived poultry-max table recomputed by script.)

- **Title:** FSIS Cooking Guideline for Meat and Poultry Products (Revised Appendix A)
- **Issuer:** USDA Food Safety and Inspection Service (FSIS), a US government work (public domain)
- **Document ID:** FSIS-GD-2021-14 (page "guidelines/2021-0014"); cover date **December 2021** (guideline "dated December 14, 2021 is final"). It "replaces all previous versions" (1999 Appendix A, 2017 Appendix A); FSIS says it will update it as new information becomes available.
- **Tables used** (printed page = PDF page number):
  - Table 2, p.35: meat, 6.5-log and 7-log
  - Table 3, p.37: chicken, 7-log, by fat %
  - Table 4, p.38: turkey, 7-log, by fat %
  - Related: Table 1 (humidity options) p.26; come-up time p.23-24; fat/species notes p.36, 39
- **Canonical landing page:** https://www.fsis.usda.gov/guidelines/2021-0014 (returned HTTP 403 to my fetch, also from `fsis-prod.fsis.usda.gov`; not read).
- **File actually read and transcribed:** https://fsistraining.fsis.usda.gov/pluginfile.php/17041/mod_resource/content/2/Appendix-A%20.pdf (92-page PDF on an FSIS training-site host; its cover says "December, 2021, Document ID: FSIS-GD-2021-14"). I verified it is the 2021 revised guideline, but could NOT compare it byte-for-byte with the copy on the main fsis.usda.gov page or check whether a later revision exists. **Before shipping, re-check the numbers against the PDF linked from the landing page.**
- The tables in the PDF are images, not text. I read them from rendered page images (220 dpi) and transcribed by eye; a script then checked row/column counts and that the 12% fat column is the maximum in every row. The transcription was independently re-checked against the PDF on 2026-12-20 (see the line at the top of this section).
- Older documents: the 1999 Appendix A and the 2017 versions are superseded by this guideline. The older "Cooked Poultry Rolls" options (160 °F instantaneous; 155 °F for cured and smoked) are kept on p.39 but FSIS recommends the fat/species tables instead. I did not fetch the separate legacy "Time-Temperature Tables for Cooking Ready-to-Eat Poultry Products" and did not confirm its status.

## 2. Tables as published

°F and the time text are as published. °C is computed `(F-32)*5/9`, 2 decimals (the PDF prints °C to 1 decimal for Table 2; e.g. 130 °F = 54.4 there, 54.44 here). Seconds = published minutes × 60, or the published seconds. `0 sec**` means instantaneous (see section 3).

### Table 2 (as published, p.35): meat, minimum internal temperature -> total dwell time

| °F (published) | °C (computed) | 6.5-log time (published) | 6.5-log s | 7-log time (published) | 7-log s |
|---|---|---|---|---|---|
| 130 | 54.44 | 112 min | 6720 | 121 min | 7260 |
| 131 | 55.00 | 89 min | 5340 | 97 min | 5820 |
| 132 | 55.56 | 71 min | 4260 | 77 min | 4620 |
| 133 | 56.11 | 56 min | 3360 | 62 min | 3720 |
| 134 | 56.67 | 45 min | 2700 | 47 min | 2820 |
| 135 | 57.22 | 36 min | 2160 | 37 min | 2220 |
| 136 | 57.78 | 28 min | 1680 | 32 min | 1920 |
| 137 | 58.33 | 23 min | 1380 | 24 min | 1440 |
| 138 | 58.89 | 18 min | 1080 | 19 min | 1140 |
| 139 | 59.44 | 15 min | 900 | 15 min | 900 |
| 140 | 60.00 | 12 min | 720 | 12 min | 720 |
| 141 | 60.56 | 9 min | 540 | 10 min | 600 |
| 142 | 61.11 | 8 min | 480 | 8 min | 480 |
| 143 | 61.67 | 6 min | 360 | 6 min | 360 |
| 144 | 62.22 | 5 min | 300 | 5 min | 300 |
| 145 | 62.78 | 4 min | 240 | 4 min | 240 |
| 146 | 63.33 | 169 sec | 169 | 182 sec | 182 |
| 147 | 63.89 | 134 sec | 134 | 144 sec | 144 |
| 148 | 64.44 | 107 sec | 107 | 115 sec | 115 |
| 149 | 65.00 | 85 sec | 85 | 91 sec | 91 |
| 150 | 65.56 | 67 sec | 67 | 72 sec | 72 |
| 151 | 66.11 | 54 sec | 54 | 58 sec | 58 |
| 152 | 66.67 | 43 sec | 43 | 46 sec | 46 |
| 153 | 67.22 | 34 sec | 34 | 37 sec | 37 |
| 154 | 67.78 | 27 sec | 27 | 29 sec | 29 |
| 155 | 68.33 | 22 sec | 22 | 23 sec | 23 |
| 156 | 68.89 | 17 sec | 17 | 19 sec | 19 |
| 157 | 69.44 | 14 sec | 14 | 15 sec | 15 |
| 158 | 70.00 | 0 sec** | 0 | 0 sec** | 0 |
| 159 | 70.56 | 0 sec** | 0 | 0 sec** | 0 |
| 160 | 71.11 | 0 sec** | 0 | 0 sec** | 0 |

### Table 3 (p.37) chicken: time to 7-log Salmonella reduction, by fat % (as published)

Cells show the published value, then seconds in brackets.

| °F | °C | 1% fat | 2% fat | 3% fat | 4% fat | 5% fat | 6% fat | 7% fat | 8% fat | 9% fat | 10% fat | 11% fat | 12% fat |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 136 | 57.78 | 63.3 min [3798] | 64.5 min [3870] | 65.7 min [3942] | 67 min [4020] | 68.4 min [4104] | 69.9 min [4194] | 71.4 min [4284] | 73 min [4380] | 74.8 min [4488] | 76.7 min [4602] | 78.9 min [4734] | 81.4 min [4884] |
| 137 | 58.33 | 50.1 min [3006] | 51 min [3060] | 52.1 min [3126] | 53.2 min [3192] | 54.3 min [3258] | 55.5 min [3330] | 56.8 min [3408] | 58.2 min [3492] | 59.7 min [3582] | 61.4 min [3684] | 63.3 min [3798] | 65.5 min [3930] |
| 138 | 58.89 | 39.7 min [2382] | 40.5 min [2430] | 41.3 min [2478] | 42.2 min [2532] | 43.2 min [2592] | 44.2 min [2652] | 45.3 min [2718] | 46.4 min [2784] | 47.7 min [2862] | 49.2 min [2952] | 50.9 min [3054] | 52.9 min [3174] |
| 139 | 59.44 | 31.6 min [1896] | 32.2 min [1932] | 32.9 min [1974] | 33.6 min [2016] | 34.4 min [2064] | 35.2 min [2112] | 36.2 min [2172] | 37.2 min [2232] | 38.3 min [2298] | 39.6 min [2376] | 41.1 min [2466] | 43 min [2580] |
| 140 | 60.00 | 25.2 min [1512] | 25.7 min [1542] | 26.2 min [1572] | 26.8 min [1608] | 27.5 min [1650] | 28.2 min [1692] | 29 min [1740] | 29.8 min [1788] | 30.8 min [1848] | 32 min [1920] | 33.4 min [2004] | 35 min [2100] |
| 141 | 60.56 | 20.1 min [1206] | 20.5 min [1230] | 21 min [1260] | 21.5 min [1290] | 22 min [1320] | 22.6 min [1356] | 23.2 min [1392] | 24 min [1440] | 24.9 min [1494] | 25.9 min [1554] | 27.1 min [1626] | 28.7 min [1722] |
| 142 | 61.11 | 16.1 min [966] | 16.4 min [984] | 16.8 min [1008] | 17.2 min [1032] | 17.6 min [1056] | 18.1 min [1086] | 18.7 min [1122] | 19.4 min [1164] | 20.1 min [1206] | 21 min [1260] | 22.1 min [1326] | 23.5 min [1410] |
| 143 | 61.67 | 13 min [780] | 13.2 min [792] | 13.5 min [810] | 13.8 min [828] | 14.2 min [852] | 14.6 min [876] | 15.1 min [906] | 15.6 min [936] | 16.3 min [978] | 17.1 min [1026] | 18.1 min [1086] | 19.3 min [1158] |
| 144 | 62.22 | 10.4 min [624] | 10.6 min [636] | 10.8 min [648] | 11.1 min [666] | 11.4 min [684] | 11.8 min [708] | 12.2 min [732] | 12.6 min [756] | 13.2 min [792] | 13.9 min [834] | 14.8 min [888] | 15.9 min [954] |
| 145 | 62.78 | 8.4 min [504] | 8.6 min [516] | 8.7 min [522] | 8.9 min [534] | 9.2 min [552] | 9.5 min [570] | 9.8 min [588] | 10.2 min [612] | 10.7 min [642] | 11.3 min [678] | 12.1 min [726] | 13 min [780] |
| 146 | 63.33 | 6.8 min [408] | 6.9 min [414] | 7 min [420] | 7.2 min [432] | 7.4 min [444] | 7.6 min [456] | 7.9 min [474] | 8.2 min [492] | 8.6 min [516] | 9.1 min [546] | 9.8 min [588] | 10.6 min [636] |
| 147 | 63.89 | 5.5 min [330] | 5.5 min [330] | 5.6 min [336] | 5.7 min [342] | 5.9 min [354] | 6.1 min [366] | 6.3 min [378] | 6.6 min [396] | 6.9 min [414] | 7.4 min [444] | 7.9 min [474] | 8.6 min [516] |
| 148 | 64.44 | 4.4 min [264] | 4.4 min [264] | 4.5 min [270] | 4.5 min [270] | 4.7 min [282] | 4.8 min [288] | 5 min [300] | 5.2 min [312] | 5.5 min [330] | 5.8 min [348] | 6.3 min [378] | 6.8 min [408] |
| 149 | 65.00 | 3.5 min [210] | 3.5 min [210] | 3.5 min [210] | 3.6 min [216] | 3.6 min [216] | 3.8 min [228] | 3.9 min [234] | 4.1 min [246] | 4.3 min [258] | 4.6 min [276] | 4.9 min [294] | 5.4 min [324] |
| 150 | 65.56 | 2.7 min [162] | 2.7 min [162] | 2.7 min [162] | 2.7 min [162] | 2.8 min [168] | 2.9 min [174] | 3 min [180] | 3.1 min [186] | 3.3 min [198] | 3.5 min [210] | 3.8 min [228] | 4.2 min [252] |
| 151 | 66.11 | 2.1 min [126] | 2 min [120] | 2 min [120] | 2.1 min [126] | 2.1 min [126] | 2.1 min [126] | 2.2 min [132] | 2.3 min [138] | 2.5 min [150] | 2.6 min [156] | 2.9 min [174] | 3.1 min [186] |
| 152 | 66.67 | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.6 min [96] | 1.6 min [96] | 1.6 min [96] | 1.7 min [102] | 1.7 min [102] | 1.8 min [108] | 1.9 min [114] | 2.1 min [126] | 2.3 min [138] |
| 153 | 67.22 | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.3 min [78] | 1.3 min [78] | 1.3 min [78] | 1.3 min [78] | 1.4 min [84] | 1.4 min [84] | 1.4 min [84] | 1.6 min [96] |
| 154 | 67.78 | 55.9 sec [55.9] | 56.9 sec [56.9] | 58 sec [58] | 59.1 sec [59.1] | 1 min [60] | 1 min [60] | 1 min [60] | 1.1 min [66] | 1.1 min [66] | 1.1 min [66] | 1.1 min [66] | 1.1 min [66] |
| 155 | 68.33 | 44.2 sec [44.2] | 45 sec [45] | 45.9 sec [45.9] | 46.8 sec [46.8] | 47.7 sec [47.7] | 48.6 sec [48.6] | 49.5 sec [49.5] | 50.4 sec [50.4] | 51.4 sec [51.4] | 52.4 sec [52.4] | 53.4 sec [53.4] | 54.4 sec [54.4] |
| 156 | 68.89 | 35 sec [35] | 35.6 sec [35.6] | 36.3 sec [36.3] | 37 sec [37] | 37.7 sec [37.7] | 38.4 sec [38.4] | 39.2 sec [39.2] | 39.9 sec [39.9] | 40.7 sec [40.7] | 41.4 sec [41.4] | 42.2 sec [42.2] | 43 sec [43] |
| 157 | 69.44 | 27.7 sec [27.7] | 28.2 sec [28.2] | 28.7 sec [28.7] | 29.3 sec [29.3] | 29.8 sec [29.8] | 30.4 sec [30.4] | 31 sec [31] | 31.6 sec [31.6] | 32.2 sec [32.2] | 32.8 sec [32.8] | 33.4 sec [33.4] | 34 sec [34] |
| 158 | 70.00 | 21.9 sec [21.9] | 22.3 sec [22.3] | 22.7 sec [22.7] | 23.2 sec [23.2] | 23.6 sec [23.6] | 24 sec [24] | 24.5 sec [24.5] | 25 sec [25] | 25.4 sec [25.4] | 25.9 sec [25.9] | 26.4 sec [26.4] | 26.9 sec [26.9] |
| 159 | 70.56 | 17.3 sec [17.3] | 17.6 sec [17.6] | 18 sec [18] | 18.3 sec [18.3] | 18.7 sec [18.7] | 19 sec [19] | 19.4 sec [19.4] | 19.8 sec [19.8] | 20.1 sec [20.1] | 20.5 sec [20.5] | 20.9 sec [20.9] | 21.3 sec [21.3] |
| 160 | 71.11 | 13.7 sec [13.7] | 14 sec [14] | 14.2 sec [14.2] | 14.5 sec [14.5] | 14.8 sec [14.8] | 15 sec [15] | 15.3 sec [15.3] | 15.6 sec [15.6] | 15.9 sec [15.9] | 16.2 sec [16.2] | 16.5 sec [16.5] | 16.9 sec [16.9] |
| 161 | 71.67 | 10.8 sec [10.8] | 11 sec [11] | 11.2 sec [11.2] | 11.5 sec [11.5] | 11.7 sec [11.7] | 11.9 sec [11.9] | 12.1 sec [12.1] | 12.4 sec [12.4] | 12.6 sec [12.6] | 12.8 sec [12.8] | 13.1 sec [13.1] | 13.3 sec [13.3] |
| 162 | 72.22 | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 9.6 sec [9.6] | 9.8 sec [9.8] | 10 sec [10] | 10.2 sec [10.2] | 10.3 sec [10.3] | 10.5 sec [10.5] |
| 163 | 72.78 | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] |
| 164 | 73.33 | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] |
| 165 | 73.89 | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] |

### Table 4 (p.38) turkey: time to 7-log Salmonella reduction, by fat % (as published)

Cells show the published value, then seconds in brackets.

| °F | °C | 1% fat | 2% fat | 3% fat | 4% fat | 5% fat | 6% fat | 7% fat | 8% fat | 9% fat | 10% fat | 11% fat | 12% fat |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 136 | 57.78 | 64 min [3840] | 64.3 min [3858] | 64.6 min [3876] | 64.9 min [3894] | 65.3 min [3918] | 65.8 min [3948] | 66.3 min [3978] | 66.9 min [4014] | 67.6 min [4056] | 68.4 min [4104] | 69.5 min [4170] | 70.8 min [4248] |
| 137 | 58.33 | 51.9 min [3114] | 52.2 min [3132] | 52.4 min [3144] | 52.8 min [3168] | 53.2 min [3192] | 53.6 min [3216] | 54.1 min [3246] | 54.7 min [3282] | 55.3 min [3318] | 56.2 min [3372] | 57.2 min [3432] | 58.5 min [3510] |
| 138 | 58.89 | 42.2 min [2532] | 42.5 min [2550] | 42.7 min [2562] | 43 min [2580] | 43.4 min [2604] | 43.8 min [2628] | 44.2 min [2652] | 44.8 min [2688] | 45.4 min [2724] | 46.2 min [2772] | 47.2 min [2832] | 48.5 min [2910] |
| 139 | 59.44 | 34.4 min [2064] | 34.6 min [2076] | 34.9 min [2094] | 35.1 min [2106] | 35.4 min [2124] | 35.8 min [2148] | 36.2 min [2172] | 36.7 min [2202] | 37.3 min [2238] | 38.1 min [2286] | 39.1 min [2346] | 40.4 min [2424] |
| 140 | 60.00 | 28.1 min [1686] | 28.3 min [1698] | 28.5 min [1710] | 28.7 min [1722] | 29 min [1740] | 29.3 min [1758] | 29.7 min [1782] | 30.2 min [1812] | 30.8 min [1848] | 31.5 min [1890] | 32.5 min [1950] | 33.7 min [2022] |
| 141 | 60.56 | 23 min [1380] | 23.2 min [1392] | 23.3 min [1398] | 23.5 min [1410] | 23.8 min [1428] | 24.1 min [1446] | 24.4 min [1464] | 24.9 min [1494] | 25.5 min [1530] | 26.2 min [1572] | 27.1 min [1626] | 28.2 min [1692] |
| 142 | 61.11 | 18.9 min [1134] | 19 min [1140] | 19.1 min [1146] | 19.3 min [1158] | 19.5 min [1170] | 19.8 min [1188] | 20.1 min [1206] | 20.5 min [1230] | 21.1 min [1266] | 21.7 min [1302] | 22.6 min [1356] | 23.7 min [1422] |
| 143 | 61.67 | 15.5 min [930] | 15.6 min [936] | 15.7 min [942] | 15.9 min [954] | 16.1 min [966] | 16.3 min [978] | 16.6 min [996] | 17 min [1020] | 17.4 min [1044] | 18 min [1080] | 18.8 min [1128] | 19.8 min [1188] |
| 144 | 62.22 | 12.8 min [768] | 12.8 min [768] | 12.9 min [774] | 13 min [780] | 13.2 min [792] | 13.4 min [804] | 13.7 min [822] | 14 min [840] | 14.4 min [864] | 15 min [900] | 15.7 min [942] | 16.6 min [996] |
| 145 | 62.78 | 10.5 min [630] | 10.6 min [636] | 10.6 min [636] | 10.7 min [642] | 10.8 min [648] | 11 min [660] | 11.3 min [678] | 11.5 min [690] | 11.9 min [714] | 12.4 min [744] | 13 min [780] | 13.8 min [828] |
| 146 | 63.33 | 8.7 min [522] | 8.7 min [522] | 8.7 min [522] | 8.8 min [528] | 8.9 min [534] | 9 min [540] | 9.2 min [552] | 9.5 min [570] | 9.8 min [588] | 10.2 min [612] | 10.8 min [648] | 11.5 min [690] |
| 147 | 63.89 | 7.1 min [426] | 7.1 min [426] | 7.1 min [426] | 7.2 min [432] | 7.3 min [438] | 7.4 min [444] | 7.5 min [450] | 7.7 min [462] | 8 min [480] | 8.4 min [504] | 8.8 min [528] | 9.4 min [564] |
| 148 | 64.44 | 5.8 min [348] | 5.8 min [348] | 5.8 min [348] | 5.8 min [348] | 5.9 min [354] | 6 min [360] | 6.1 min [366] | 6.3 min [378] | 6.5 min [390] | 6.8 min [408] | 7.2 min [432] | 7.7 min [462] |
| 149 | 65.00 | 4.7 min [282] | 4.7 min [282] | 4.7 min [282] | 4.7 min [282] | 4.7 min [282] | 4.8 min [288] | 4.9 min [294] | 5 min [300] | 5.2 min [312] | 5.4 min [324] | 5.8 min [348] | 6.2 min [372] |
| 150 | 65.56 | 3.8 min [228] | 3.7 min [222] | 3.7 min [222] | 3.7 min [222] | 3.7 min [222] | 3.8 min [228] | 3.9 min [234] | 4 min [240] | 4.1 min [246] | 4.3 min [258] | 4.5 min [270] | 4.9 min [294] |
| 151 | 66.11 | 3 min [180] | 2.9 min [174] | 2.9 min [174] | 2.9 min [174] | 2.9 min [174] | 2.9 min [174] | 3 min [180] | 3.1 min [186] | 3.2 min [192] | 3.3 min [198] | 3.5 min [210] | 3.8 min [228] |
| 152 | 66.67 | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.3 min [138] | 2.4 min [144] | 2.5 min [150] | 2.7 min [162] | 2.8 min [168] |
| 153 | 67.22 | 1.8 min [108] | 1.8 min [108] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 1.9 min [114] | 2.1 min [126] |
| 154 | 67.78 | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.5 min [90] | 1.6 min [96] | 1.6 min [96] | 1.6 min [96] |
| 155 | 68.33 | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.2 min [72] | 1.3 min [78] | 1.3 min [78] | 1.3 min [78] | 1.3 min [78] | 1.3 min [78] |
| 156 | 68.89 | 59 sec [59] | 59.3 sec [59.3] | 59.5 sec [59.5] | 59.8 sec [59.8] | 1 min [60] | 1 min [60] | 1 min [60] | 1 min [60] | 1 min [60] | 1 min [60] | 1 min [60] | 1 min [60] |
| 157 | 69.44 | 47.9 sec [47.9] | 48.1 sec [48.1] | 48.3 sec [48.3] | 48.5 sec [48.5] | 48.8 sec [48.8] | 49 sec [49] | 49.2 sec [49.2] | 49.5 sec [49.5] | 49.7 sec [49.7] | 49.9 sec [49.9] | 50.2 sec [50.2] | 50.4 sec [50.4] |
| 158 | 70.00 | 38.8 sec [38.8] | 39 sec [39] | 39.2 sec [39.2] | 39.4 sec [39.4] | 39.6 sec [39.6] | 39.8 sec [39.8] | 40 sec [40] | 40.1 sec [40.1] | 40.3 sec [40.3] | 40.5 sec [40.5] | 40.7 sec [40.7] | 40.9 sec [40.9] |
| 159 | 70.56 | 31.5 sec [31.5] | 31.7 sec [31.7] | 31.8 sec [31.8] | 32 sec [32] | 32.1 sec [32.1] | 32.3 sec [32.3] | 32.4 sec [32.4] | 32.6 sec [32.6] | 32.7 sec [32.7] | 32.9 sec [32.9] | 33 sec [33] | 33.2 sec [33.2] |
| 160 | 71.11 | 25.6 sec [25.6] | 25.7 sec [25.7] | 25.8 sec [25.8] | 26 sec [26] | 26.1 sec [26.1] | 26.2 sec [26.2] | 26.3 sec [26.3] | 26.4 sec [26.4] | 26.6 sec [26.6] | 26.7 sec [26.7] | 26.8 sec [26.8] | 26.9 sec [26.9] |
| 161 | 71.67 | 20.8 sec [20.8] | 20.9 sec [20.9] | 21 sec [21] | 21.1 sec [21.1] | 21.2 sec [21.2] | 21.3 sec [21.3] | 21.4 sec [21.4] | 21.5 sec [21.5] | 21.6 sec [21.6] | 21.7 sec [21.7] | 21.8 sec [21.8] | 21.9 sec [21.9] |
| 162 | 72.22 | 16.9 sec [16.9] | 16.9 sec [16.9] | 17 sec [17] | 17.1 sec [17.1] | 17.2 sec [17.2] | 17.3 sec [17.3] | 17.3 sec [17.3] | 17.4 sec [17.4] | 17.5 sec [17.5] | 17.6 sec [17.6] | 17.7 sec [17.7] | 17.7 sec [17.7] |
| 163 | 72.78 | 13.7 sec [13.7] | 13.7 sec [13.7] | 13.8 sec [13.8] | 13.9 sec [13.9] | 13.9 sec [13.9] | 14 sec [14] | 14.1 sec [14.1] | 14.1 sec [14.1] | 14.2 sec [14.2] | 14.3 sec [14.3] | 14.3 sec [14.3] | 14.4 sec [14.4] |
| 164 | 73.33 | 11.1 sec [11.1] | 11.2 sec [11.2] | 11.2 sec [11.2] | 11.3 sec [11.3] | 11.3 sec [11.3] | 11.4 sec [11.4] | 11.4 sec [11.4] | 11.5 sec [11.5] | 11.5 sec [11.5] | 11.6 sec [11.6] | 11.6 sec [11.6] | 11.7 sec [11.7] |
| 165 | 73.89 | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] | 0 sec** [0] |

**Conservative column for poultry.** In both Table 3 and Table 4 the **12% fat** column is the longest time at every temperature (checked for all 30 rows). FSIS also says (p.39) that 12% fat values may be used for products with more than 12% fat or unknown fat. Chicken and turkey differ: chicken is longer at 136-141 °F, turkey longer from 142 °F up. FSIS says for other or mixed poultry species to take the longest dwell time of the chicken and turkey tables (p.36). The last table is that max (derived by me, not published).

### Derived conservative poultry column (NOT published; computed as max over 12% fat chicken and 12% fat turkey)

| °F | °C | chicken 12% s | turkey 12% s | max s |
|---|---|---|---|---|
| 136 | 57.78 | 4884 | 4248 | 4884 |
| 137 | 58.33 | 3930 | 3510 | 3930 |
| 138 | 58.89 | 3174 | 2910 | 3174 |
| 139 | 59.44 | 2580 | 2424 | 2580 |
| 140 | 60.00 | 2100 | 2022 | 2100 |
| 141 | 60.56 | 1722 | 1692 | 1722 |
| 142 | 61.11 | 1410 | 1422 | 1422 |
| 143 | 61.67 | 1158 | 1188 | 1188 |
| 144 | 62.22 | 954 | 996 | 996 |
| 145 | 62.78 | 780 | 828 | 828 |
| 146 | 63.33 | 636 | 690 | 690 |
| 147 | 63.89 | 516 | 564 | 564 |
| 148 | 64.44 | 408 | 462 | 462 |
| 149 | 65.00 | 324 | 372 | 372 |
| 150 | 65.56 | 252 | 294 | 294 |
| 151 | 66.11 | 186 | 228 | 228 |
| 152 | 66.67 | 138 | 168 | 168 |
| 153 | 67.22 | 96 | 126 | 126 |
| 154 | 67.78 | 66 | 96 | 96 |
| 155 | 68.33 | 54.4 | 78 | 78 |
| 156 | 68.89 | 43 | 60 | 60 |
| 157 | 69.44 | 34 | 50.4 | 50.4 |
| 158 | 70.00 | 26.9 | 40.9 | 40.9 |
| 159 | 70.56 | 21.3 | 33.2 | 33.2 |
| 160 | 71.11 | 16.9 | 26.9 | 26.9 |
| 161 | 71.67 | 13.3 | 21.9 | 21.9 |
| 162 | 72.22 | 10.5 | 17.7 | 17.7 |
| 163 | 72.78 | 0 | 14.4 | 14.4 |
| 164 | 73.33 | 0 | 11.7 | 11.7 |
| 165 | 73.89 | 0 | 0 | 0 |

## 3. What the tables assume, and warnings (from the document)

- **Pathogen / target:** *Salmonella* as indicator organism. Table 2 gives **6.5-log** (roast, cooked and corned beef standard) and **7-log** reduction for meat; poultry is **7-log** (regulatory standard for cooked poultry). Table 6 (not transcribed) is a 5-log table that applies only with extra documentation (alternative lethality).
- **Temperature:** "minimum internal temperatures that must be met in all parts of the meat product for the total dwell time listed" (p.35). The tables list **internal** temperature; surface temperature is not acceptable. So the timer starts when the coldest point reaches the temperature, and both time and temperature must be met.
- **Instantaneous:** Table 2 note 5: reductions are achieved instantly (0 s) at **158 °F or above** for meat. Poultry notes 8/11: 7-log is instant where the table says 0 sec.
- **Critical operating parameters besides time-temperature:**
  - **Relative humidity:** needed for moist cooking and surface lethality (Table 1, p.26). The ≥145 °F rows (blue box) may use humidity Options 1-2 (steam injection or sealed oven, with at least 1 hour cooking); all rows may use Option 3 or 4 (≥90% RH for 25% of cooking time or 1 hour, or for the whole cook). Below 145 °F use Option 3 or 4. The guideline treats dry-heat processes (e.g. very hot short cooks, open-pit barbecue) as "scientific gaps" without validated lethality.
  - **Come-up time:** FSIS recommends total time between 50 and 130 °F be **6 hours or less** (limits *S. aureus* growth).
  - **Poultry:** species (chicken/turkey) and fat % matter; fat raises heat tolerance.
- **Scope:** written for industrial establishments (HACCP, cooking in ovens). The guideline is advisory ("does not have the force and effect of law"). It is not written for home cooking, short sous-vide of single cuts, or microwave cooking (listed under products/processes needing extra support). Using it in a consumer app is an extrapolation: say so in the app's help text.
- Products with a long come-up time, unvalidated high-temperature short cooking, microwave and others are listed in Table 5 as scientific gaps.

## 4. Which table to use in the app

- **Poultry:** Table 3/4, 12% fat column, using the derived max of chicken and turkey (chicken for chicken only is acceptable, turkey for turkey only). For a plain "poultry" setting use the derived max table. Instant at **165 °F (73.9 °C)** in both tables at 12% fat (chicken 12% reaches 0 s at 163 °F, turkey at 165 °F). The table does not go below 136 °F; no guidance exists below that, so show none.
- **Other meat (beef, pork, lamb):** Table 2, **7-log** column (more conservative than 6.5-log; the 6.5-log column is the regulatory target for roast/cooked/corned beef). Instant at **158 °F (70.0 °C)** and above. Table 2 covers 130-160 °F only. Whether the table's "meat" extends to pork and lamb whole cuts is not something I checked in the scope section; flag this when citing.
- Remember that the hold time is only valid if humidity/come-up-time conditions hold; a probe cannot measure humidity.

