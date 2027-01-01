import { mount } from 'svelte'
import App from './App.svelte'
import './page.css'

// The page must not run hidden inside another page.
if (window.top === window.self) mount(App, { target: document.getElementById('app') })
else document.body.textContent = 'Open DrugSafe-Link in its own tab.'
