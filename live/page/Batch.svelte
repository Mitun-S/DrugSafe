<script>
  import { own } from './text.js'
  let { tongue } = $props()
  const lines = [
    { k: 'name', big: true, text: 'Examplol 500' },
    { k: 'content', text: 'Paracetamol Tablets IP 500 mg' },
    { k: 'maker', text: 'Made by: Example Labs, Chennai' },
    { k: 'licence', text: 'Mfg. Lic. No.: TN 0042/D' },
    { k: 'batch', text: 'B.No.: EX 2041' },
    { k: 'mfg', text: 'MFG: 05/2025' },
    { k: 'exp', text: 'EXP: 04/2027' },
    { k: 'price', text: 'M.R.P. Rs. 18.60 incl. of all taxes' },
  ]
  let hit = $state.raw(null) // the line itself, not a copy of it
</script>

<div class="pack">
  {#each lines as l}<button class={{ big: l.big, picked: hit === l, found: hit === l && l.k === 'batch' }} aria-pressed={hit === l} onclick={() => (hit = l)}>{l.text}</button>{/each}
</div>
<p class="say" aria-live="polite">{own(tongue, hit ? `l_${hit.k}` : 'tap')}</p>
<p class="small">{own(tongue, 'drawn')}</p>

<style>
  .pack { display: grid; grid-template-columns: repeat(2, minmax(0, auto)); gap: 0.15rem 1rem; justify-content: start; padding: min(1.6rem, 6vw) min(1.4rem, 5vw); border-radius: 1.2rem; background: repeating-linear-gradient(115deg, #d4d9e1 0 2px, #dfe3ea 2px 7px); }
  button { grid-column: 1 / -1; justify-content: flex-start; min-height: 2.9rem; padding: 0.2rem 0.6rem; border-radius: 0.5rem; background: none; font-weight: 500; text-align: left; }
  button:hover:not(.picked) { background: rgb(255 255 255 / 0.6); }
  .big { font-size: min(2.3rem, 11vw); font-weight: 800; line-height: 1.1; }
  .picked { background: #fff; }
  .found { background: var(--action); color: #fff; }
  .say { min-height: 6.5rem; margin: 1.1rem 0 0.5rem; font-size: 1.25rem; line-height: 1.35; font-weight: 600; }
</style>
