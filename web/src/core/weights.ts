// Written by: node eval/match.ts learn. Do not edit by hand.
import type { Weights } from './score.ts'
export const WEIGHTS: Weights = {
 "batch": {
  "short": {
   "exact": 14.25,
   "lookalike": 13.82,
   "one": 9.73,
   "two": 9.73
  },
  "mid": {
   "exact": 19.91,
   "lookalike": 16.07,
   "one": 10.39,
   "two": 9.73
  },
  "long": {
   "exact": 18.28,
   "lookalike": 16.64,
   "one": 10.73,
   "two": 6.06
  }
 },
 "exp": {
  "same": 4.87,
  "digit": -2.48,
  "different": -12.08,
  "missing": 0
 },
 "maker": {
  "found": 7.25,
  "not_found": -1.57,
  "missing": 0
 },
 "product": {
  "found": 5.97,
  "not_found": -2.54,
  "missing": 0
 },
 "match": 5,
 "near": 20
}
