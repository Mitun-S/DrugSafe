import { createRoot } from 'react-dom/client'
import { App } from './App.tsx'
import '@fontsource-variable/catamaran'
import '@fontsource-variable/doto'
import './style.css'
createRoot(document.getElementById('root')!).render(<App />)
