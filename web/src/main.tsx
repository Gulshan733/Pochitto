import { createRoot } from 'react-dom/client'
import '@fontsource-variable/manrope'
import './styles.css'
import Deck from './Deck'
import Editor from './Editor'

createRoot(document.getElementById('root')!).render(location.pathname === '/editor' ? <Editor /> : <Deck />)
