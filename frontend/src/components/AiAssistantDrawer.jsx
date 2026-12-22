import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Sparkles, X, Send, Bot, Cpu, ArrowUpRight, Loader2 } from 'lucide-react'
import { api } from '../lib/api'
import { useStore } from '../context/StoreContext'
import { formatCurrency, getEffectivePrice } from '../lib/constants'

const QUICK_PROMPTS = [
  'Best laptops under ₹65000',
  'Compare monitors in stock',
  'PC components under ₹40000',
  'Check my recent orders',
]

export default function AiAssistantDrawer() {
  const { aiDrawerOpen, setAiDrawerOpen } = useStore()
  const [input, setInput] = useState('')
  const [loading, setLoading] = useState(false)
  const [lastMode, setLastMode] = useState('fallback')
  const [messages, setMessages] = useState([
    {
      role: 'assistant',
      text: 'Hi! Ask me to recommend tech gear within a budget, compare live stock, or check your personal V DigitaL SpacE orders when signed in.',
      suggestedProducts: [],
      mode: 'fallback',
    },
  ])

  if (!aiDrawerOpen) return null

  async function sendPrompt(text) {
    const trimmed = text.trim()
    if (!trimmed || loading) return
    setInput('')
    const history = messages.slice(-4).map((m) => ({ role: m.role, text: m.text }))
    setMessages((prev) => [...prev, { role: 'user', text: trimmed }])
    setLoading(true)
    try {
      const resp = await api.aiAssistant(trimmed, history)
      setLastMode(resp.mode || 'fallback')
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          text: resp.content,
          suggestedProducts: resp.suggestedProducts || [],
          mode: resp.mode || 'fallback',
        },
      ])
    } catch (err) {
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          text: err.message || 'Unable to reach AI assistant right now.',
          suggestedProducts: [],
          mode: 'fallback',
        },
      ])
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-900/40 backdrop-blur-[2px]">
      <div
        className="flex h-full w-full max-w-md flex-col bg-white shadow-2xl dark:bg-slate-900 animate-slide-in-right"
        role="dialog"
        aria-label="V DigitaL SpacE AI Shopping Assistant"
      >
        <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4 dark:border-slate-800">
          <div className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-blue-600 text-white">
              <Sparkles className="h-4 w-4" />
            </span>
            <div>
              <h2 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                V DigitaL SpacE AI Assistant
              </h2>
              <div className="flex items-center gap-1.5 text-[11px] text-slate-500 dark:text-slate-400">
                <Cpu className="h-3 w-3" />
                <span>{lastMode === 'gemini' ? 'Gemini AI Live' : 'Deterministic Local Mode'}</span>
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setAiDrawerOpen(false)}
            aria-label="Close AI Assistant"
            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white cursor-pointer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex flex-wrap gap-1.5 border-b border-slate-100 bg-slate-50/70 px-4 py-2.5 dark:border-slate-800 dark:bg-slate-950/40">
          {QUICK_PROMPTS.map((chip) => (
            <button
              key={chip}
              type="button"
              onClick={() => sendPrompt(chip)}
              disabled={loading}
              className="rounded-full border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium text-slate-700 transition hover:border-blue-300 hover:text-blue-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:border-blue-500 cursor-pointer"
            >
              {chip}
            </button>
          ))}
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto px-4 py-4">
          {messages.map((m, idx) => (
            <div
              key={idx}
              className={`flex flex-col ${m.role === 'user' ? 'items-end' : 'items-start'}`}
            >
              <div
                className={`max-w-[88%] rounded-2xl px-3.5 py-2.5 text-sm whitespace-pre-line ${
                  m.role === 'user'
                    ? 'bg-slate-900 text-white dark:bg-blue-600'
                    : 'border border-slate-200 bg-slate-50 text-slate-800 dark:border-slate-800 dark:bg-slate-800/80 dark:text-slate-100'
                }`}
              >
                {m.role === 'assistant' && (
                  <div className="mb-1 flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-wider text-blue-600 dark:text-blue-400">
                    <Bot className="h-3 w-3" />
                    {m.mode === 'gemini' ? 'Gemini AI' : 'Grounded Catalog'}
                  </div>
                )}
                {m.text}
              </div>

              {m.suggestedProducts?.length > 0 && (
                <div className="mt-2 grid w-full max-w-[92%] gap-2">
                  {m.suggestedProducts.map((p) => (
                    <Link
                      key={p.id}
                      to={`/products/${p.id}`}
                      onClick={() => setAiDrawerOpen(false)}
                      className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs transition hover:border-blue-400 dark:border-slate-700 dark:bg-slate-800"
                    >
                      <div className="min-w-0 pr-2">
                        <p className="font-semibold text-slate-900 dark:text-white truncate">
                          {p.name}
                        </p>
                        <p className="text-[11px] text-slate-500 dark:text-slate-400">
                          {p.categoryName} · {p.availableQuantity} in stock
                        </p>
                      </div>
                      <span className="inline-flex items-center gap-1 font-bold text-slate-900 dark:text-blue-300 tabular-nums shrink-0">
                        {formatCurrency(getEffectivePrice(p))}
                        <ArrowUpRight className="h-3.5 w-3.5" />
                      </span>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          ))}
          {loading && (
            <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
              <Loader2 className="h-3.5 w-3.5 animate-spin text-blue-600" />
              Checking live V DigitaL SpacE data...
            </div>
          )}
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault()
            sendPrompt(input)
          }}
          className="flex items-center gap-2 border-t border-slate-200 p-3 dark:border-slate-800"
        >
          <input
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Ask about gear, budget, or your orders..."
            className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
          />
          <button
            type="submit"
            disabled={loading || !input.trim()}
            className="inline-flex h-10 w-10 items-center justify-center rounded-xl bg-slate-900 text-white transition hover:bg-blue-600 disabled:opacity-50 dark:bg-blue-600 dark:hover:bg-blue-500 cursor-pointer"
            aria-label="Send message"
          >
            <Send className="h-4 w-4" />
          </button>
        </form>
      </div>
    </div>
  )
}
