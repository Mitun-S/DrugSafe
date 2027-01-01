<script>
  const lines = [
    { k: 'name', big: true, text: 'Examplol 500', say: 'This is the name. Thousands of batches have the same name, and only some of them failed.' },
    { k: 'content', text: 'Paracetamol Tablets IP 500 mg', say: 'This is the content. It tells what is inside, not when this pack was made.' },
    { k: 'maker', text: 'Made by: Example Labs, Chennai', say: 'This is the maker. Your pack is one of many they made.' },
    { k: 'licence', text: 'Mfg. Lic. No.: TN 0042/D', say: 'This is the licence of the factory. It is the same on all its packs and is often taken for the batch number.' },
    { k: 'batch', text: 'B.No.: EX 2041', say: 'Yes, this is the batch number. All packs made together carry it, and the government lists failed medicines by it. Packs write it as B.No., Batch No. or Lot.' },
    { k: 'mfg', text: 'MFG: 05/2025', say: 'This is the month in which it was made.' },
    { k: 'exp', text: 'EXP: 04/2027', say: 'This is the expiry date. The app compares it too, because two makers can use the same batch number.' },
    { k: 'price', text: 'M.R.P. Rs. 18.60 incl. of all taxes', say: 'This is the price.' },
  ]
  let hit = $state.raw(null) // the line itself, not a copy of it
</script>

<div class="pack">
  {#each lines as l}<button class={{ big: l.big, picked: hit === l, found: hit === l && l.k === 'batch' }} aria-pressed={hit === l} onclick={() => (hit = l)}>{l.text}</button>{/each}
</div>
<p class="say" aria-live="polite">{hit?.say ?? 'Tap a line on the pack.'}</p>
<p class="small">A drawn pack. Medicine and maker are made up.</p>

<style>
  .pack { display: grid; grid-template-columns: repeat(2, auto); gap: 0.15rem 1rem; justify-content: start; padding: 1.6rem 1.4rem; border-radius: 1.2rem; background: repeating-linear-gradient(115deg, #d4d9e1 0 2px, #dfe3ea 2px 7px); }
  button { grid-column: 1 / -1; justify-content: flex-start; min-height: 2.9rem; padding: 0.2rem 0.6rem; border-radius: 0.5rem; background: none; font-weight: 500; text-align: left; }
  button:hover:not(.picked) { background: rgb(255 255 255 / 0.6); }
  .big { font-size: 2.3rem; font-weight: 800; line-height: 1.1; }
  .picked { background: #fff; }
  .found { background: var(--action); color: #fff; }
  .say { min-height: 6.5rem; margin: 1.1rem 0 0.5rem; font-size: 1.25rem; line-height: 1.35; font-weight: 600; }
</style>
