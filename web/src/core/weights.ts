// Written by: node eval/match.ts learn. Do not edit by hand.
import type { Weights } from './score.ts'
export const WEIGHTS: Weights = {
 "batch": {
  "short": {
   "exact": 14.66,
   "lookalike": 11.41,
   "one": 10.13,
   "two": 10.13
  },
  "mid": {
   "exact": 17.53,
   "lookalike": 16.93,
   "one": 11.03,
   "two": 10.14
  },
  "long": {
   "exact": 18.36,
   "lookalike": 16.55,
   "one": 11.31,
   "two": 2.56
  }
 },
 "exp": {
  "same": 5.27,
  "digit": -2.13,
  "different": -12.55,
  "missing": 0
 },
 "maker": {
  "found": 7.27,
  "not_found": -1.56,
  "missing": 0
 },
 "product": {
  "found": 6.05,
  "not_found": -2.82,
  "missing": 0
 },
 "match": 5,
 "near": 15.5,
 "common": {
  "paracetamol": 3.32,
  "vitamin": 3.86,
  "calcium": 4.1,
  "guaiphenesin": 4.54,
  "telmisartan": 4.55,
  "ambroxol": 4.58,
  "amoxicillin": 4.65,
  "potassium": 4.73,
  "pantoprazole": 4.93,
  "clavulanate": 4.98,
  "folic": 5.06,
  "menthol": 5.1,
  "aceclofenac": 5.15,
  "rabeprazole": 5.19,
  "terbutaline": 5.26,
  "chlorpheniramine": 5.31,
  "phenylephrine": 5.35,
  "domperidone": 5.38,
  "albendazole": 5.44,
  "levocetirizine": 5.48,
  "carbonate": 5.55,
  "diclofenac": 5.67,
  "plus": 5.85,
  "glimepiride": 5.88,
  "montelukast": 5.88,
  "cefixime": 5.88,
  "ofloxacin": 5.92,
  "levosalbutamol": 5.92
 }
}
