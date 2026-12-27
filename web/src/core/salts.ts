// Short names and spellings that bills, brands and the official lists use for the same thing.
// Each entry was written by hand. A name that could mean two medicines is left out (AZ, CIP, MET, DOM).
const SAME: Record<string, string> = {
  pcm: 'paracetamol', para: 'paracetamol', acetaminophen: 'paracetamol', amoxycillin: 'amoxicillin', amoxy: 'amoxicillin', amox: 'amoxicillin',
  clav: 'clavulanate', clavulanic: 'clavulanate', panto: 'pantoprazole', pantop: 'pantoprazole', rabe: 'rabeprazole', omez: 'omeprazole', domp: 'domperidone',
  telmi: 'telmisartan', amlo: 'amlodipine', atorva: 'atorvastatin', rosuva: 'rosuvastatin', glim: 'glimepiride', gliclaz: 'gliclazide', metf: 'metformin',
  cefpo: 'cefpodoxime', cetrizine: 'cetirizine', cetriz: 'cetirizine', levocetrizine: 'levocetirizine', levocet: 'levocetirizine', monte: 'montelukast', ambrox: 'ambroxol',
  azithro: 'azithromycin', cipro: 'ciprofloxacin', oflox: 'ofloxacin', levoflox: 'levofloxacin', norflox: 'norfloxacin', metro: 'metronidazole', ornida: 'ornidazole',
  aceclo: 'aceclofenac', diclo: 'diclofenac', ibu: 'ibuprofen', serratio: 'serratiopeptidase', dexa: 'dexamethasone', beta: 'betamethasone', genta: 'gentamicin', gentamycin: 'gentamicin',
  ondan: 'ondansetron', guaifenesin: 'guaiphenesin', chlorphenamine: 'chlorpheniramine', cpm: 'chlorpheniramine', ctz: 'cetirizine', albend: 'albendazole', iver: 'ivermectin',
  salbutamol: 'salbutamol', albuterol: 'salbutamol', ors: 'rehydration', vit: 'vitamin', vita: 'vitamin', mecobalamin: 'methylcobalamin', cholecalciferol: 'colecalciferol', frusemide: 'furosemide',
  tab: 'tablet', tabs: 'tablet', cap: 'capsule', caps: 'capsule', inj: 'injection', syp: 'syrup', syr: 'syrup', susp: 'suspension', oint: 'ointment', soln: 'solution', sol: 'solution',
  hcl: 'hydrochloride', hci: 'hydrochloride', hbr: 'hydrobromide', sod: 'sodium', pot: 'potassium', calc: 'calcium', phos: 'phosphate', sulph: 'sulphate',
  pvt: 'private', ltd: 'limited', pharm: 'pharma', labs: 'laboratories', lab: 'laboratories', mfg: 'manufacturing',
}
/** Lower case words, with short names written out and sulf- spelt sulph-. */
export const plain = (s: string): string[] =>
  s.toLowerCase().replace(/\b([a-z])\.(?=[a-z]\b)/g, '$1').replace(/[^a-z]+/g, ' ').trim().split(' ').map(w => SAME[w] ?? w.replace(/^sulf/, 'sulph').replace(/ceph/, 'cef'))
