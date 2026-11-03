import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import ReactMarkdown from 'react-markdown';
import remarkGfm from 'remark-gfm';
import remarkMath from 'remark-math';
import rehypeKatex from 'rehype-katex';
import 'katex/dist/katex.min.css';
import { useAuth } from '@/hooks/useAuth';
import { AiUsageDisplay } from '@/features/subscriptions/access';
import { featureModulesService as api } from '@/services/featureModulesService';
import type { TutorSession } from '@/types';
import './student-tutor.css';

const subjects = ['MATHEMATICS', 'ENGLISH', 'SCIENCE', 'BIOLOGY', 'CHEMISTRY', 'PHYSICS', 'ACCOUNTING', 'COMPUTER_STUDIES', 'GENERAL_STUDY_HELP'];
export function TutorMarkdown({ content }: { content: string }) {
  return <ReactMarkdown remarkPlugins={[remarkGfm, remarkMath]} rehypePlugins={[[rehypeKatex, { trust: false, strict: 'ignore' }]]}
    components={{ a: props => <a {...props} target="_blank" rel="noopener noreferrer" />, img: () => null }}>{content}</ReactMarkdown>;
}

export function StudentAiTutorPage() {
  const { user } = useAuth();
  const [params, setParams] = useSearchParams();
  const qc = useQueryClient();
  const id = params.get('chat') || '';
  const [subject, setSubject] = useState(subjects.includes(params.get('subject') || '') ? params.get('subject')! : 'MATHEMATICS');
  const [draft, setDraft] = useState(params.get('topic') ? `Help me learn ${params.get('topic')}. ${params.get('objective') || ''}` : '');
  const [busy, setBusy] = useState(false);
  const busyRef = useRef(false);
  const [error, setError] = useState('');
  const [drawer, setDrawer] = useState(false);
  const [renaming, setRenaming] = useState('');
  const [title, setTitle] = useState('');
  const [deleting, setDeleting] = useState('');
  const follow = useRef(true);
  const viewport = useRef<HTMLDivElement>(null);
  const pending = useRef<{ id: string; question: string; key: string }>();
  const chatsKey = ['tutor-chats', user?.id];
  const chatKey = ['tutor-chat', user?.id, id];
  const chats = useQuery({ queryKey: chatsKey, queryFn: api.tutorSessions });
  const chat = useQuery({ queryKey: chatKey, queryFn: () => api.tutorSession(id), enabled: !!id, retry: false });
  const storageKey = `tutor-draft:${user?.id}:${id || 'new'}`;
  useEffect(() => {
    if (!params.get('chat') && !params.get('topic')) {
      const saved = localStorage.getItem(`tutor-active:${user?.id}`);
      if (saved) setParams({ chat: saved }, { replace: true });
    }
  }, [user?.id]);
  useEffect(() => {
    pending.current = undefined;
    if (id) localStorage.setItem(`tutor-active:${user?.id}`, id);
    setError('');
    const saved = localStorage.getItem(storageKey);
    setDraft(saved || (params.get('topic') ? `Help me learn ${params.get('topic')}. ${params.get('objective') || ''}` : ''));
    follow.current = true;
  }, [storageKey]);
  useEffect(() => { if (chat.data) setSubject(chat.data.subject); }, [chat.data]);
  useEffect(() => { if (follow.current && viewport.current) viewport.current.scrollTop = viewport.current.scrollHeight; }, [chat.data, busy]);
  const choose = (next: string) => { localStorage.setItem(`tutor-active:${user?.id}`, next); setParams(next ? { chat: next } : {}); setDrawer(false); setError(''); };
  const changeDraft = (value: string) => { setDraft(value); localStorage.setItem(storageKey, value); };
  const refresh = () => { void qc.invalidateQueries({ queryKey: chatsKey }); void qc.invalidateQueries({ queryKey: ['subscription-access'] }); };
  async function send(retry?: { question: string; key: string }) {
    if (busyRef.current || (!draft.trim() && !retry) || (id && !chat.data)) return;
    busyRef.current = true; setBusy(true); setError(''); follow.current = true;
    let activeId = id;
    const question = retry?.question || draft.trim();
    try {
      if (!activeId) {
        const created = await api.createTutorChat(subject);
        activeId = created.id;
        qc.setQueryData(['tutor-chat', user?.id, activeId], created);
        localStorage.setItem(`tutor-draft:${user?.id}:${activeId}`, question);
        localStorage.removeItem(storageKey);
        choose(activeId);
      }
      const stored = chat.data?.messages.find(m => m.sender === 'STUDENT' && m.status === 'FAILED' && m.message === question);
      const key = retry?.key || stored?.clientMessageId || (pending.current?.question === question ? pending.current.key : crypto.randomUUID());
      pending.current = { id: activeId, question, key };
      // Persist the request ID before the network call so a timeout/refresh can replay safely.
      const requestKey = `tutor-request:${user?.id}:${activeId}`;
      const previous = JSON.parse(localStorage.getItem(requestKey) || 'null') as { question: string; key: string } | null;
      const actualKey = previous?.question === question ? previous.key : key;
      localStorage.setItem(requestKey, JSON.stringify({ question, key: actualKey }));
      const result = await api.askTutor({ sessionId: activeId, subject, question, clientMessageId: actualKey });
      qc.setQueryData<TutorSession>(['tutor-chat', user?.id, activeId], old => ({ ...old!, id: activeId, subject: result.subject, messages: result.messages }));
      setDraft(''); localStorage.removeItem(`tutor-draft:${user?.id}:${activeId}`); localStorage.removeItem(requestKey); pending.current = undefined;
    } catch (failure) {
      setDraft(question);
      setError((failure as { message?: string })?.message || 'Could not complete your request. Your draft is saved.');
      if (activeId) void qc.invalidateQueries({ queryKey: ['tutor-chat', user?.id, activeId] });
    } finally { busyRef.current = false; setBusy(false); refresh(); }
  }
  async function edit(action: () => Promise<unknown>) {
    setError(''); busyRef.current = true; setBusy(true);
    try { await action(); refresh(); } catch { setError('Could not update this chat. Please try again.'); }
    finally { busyRef.current = false; setBusy(false); }
  }
  return <section className="tutor-page">
    <header className="tutor-heading"><div><h1>EduRite Tutor</h1><p>Learn step by step. Ask questions and keep exploring.</p></div><button className="tutor-history-toggle" aria-expanded={drawer} onClick={() => setDrawer(!drawer)}>Chat history</button></header>
    <AiUsageDisplay />
    <div className="tutor-workspace">
      <aside className={`tutor-history ${drawer ? 'is-open' : ''}`} aria-label="Saved chats">
        <button disabled={busy} onClick={() => { localStorage.removeItem(`tutor-draft:${user?.id}:new`); choose(''); setSubject('MATHEMATICS'); setDraft(''); }}>+ New chat</button><h2>Saved chats</h2>
        {chats.isPending && <p role="status">Loading chats…</p>}
        {chats.isError && <p role="alert">Could not load chats. <button onClick={() => chats.refetch()}>Retry</button></p>}
        {chats.data?.map(item => <div className="tutor-history-item" key={item.id}>
          <button disabled={busy} aria-current={id === item.id ? 'page' : undefined} onClick={() => choose(item.id)}><strong>{item.title}</strong><small>{item.subject.replace(/_/g, ' ')}</small></button>
          <div><button disabled={busy} aria-label={`Rename ${item.title}`} onClick={() => { setRenaming(item.id); setTitle(item.title); }}>Rename</button><button disabled={busy} aria-label={`Delete ${item.title}`} onClick={() => setDeleting(item.id)}>Delete</button></div>
          {renaming === item.id && <form onSubmit={e => { e.preventDefault(); void edit(async () => { await api.updateTutorChat(item.id, { title: title.trim() }); setRenaming(''); }); }}><input aria-label="Chat title" maxLength={255} value={title} onChange={e => setTitle(e.target.value)} autoFocus /><button disabled={busy || !title.trim()}>Save</button><button type="button" onClick={() => setRenaming('')}>Cancel</button></form>}
          {deleting === item.id && <div role="alert"><p>Delete this chat and all its messages?</p><button disabled={busy} onClick={() => void edit(async () => { await api.deleteTutorChat(item.id); if (id === item.id) choose(''); qc.removeQueries({ queryKey: ['tutor-chat', user?.id, item.id] }); localStorage.removeItem(`tutor-draft:${user?.id}:${item.id}`); localStorage.removeItem(`tutor-request:${user?.id}:${item.id}`); setDeleting(''); })}>Confirm deletion</button><button onClick={() => setDeleting('')}>Cancel</button></div>}
        </div>)}
      </aside>
      <div className="tutor-conversation">
        <label className="tutor-subject">Subject <select aria-label="Subject" value={subject} disabled={busy || (!!id && !chat.data)} onChange={e => { const next = e.target.value; if (!id) setSubject(next); else void edit(async () => { await api.updateTutorChat(id, { subject: next }); setSubject(next); void qc.invalidateQueries({ queryKey: chatKey }); }); }}>{subjects.map(s => <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>)}</select></label>
        <div className="tutor-messages" ref={viewport} onScroll={e => { const el = e.currentTarget; follow.current = el.scrollHeight - el.scrollTop - el.clientHeight < 90; }}>
          {id && chat.isPending && <p role="status">Loading conversation…</p>}
          {chat.isError && <p role="alert">Could not open this chat. <button onClick={() => chat.refetch()}>Retry</button></p>}
          {!id && <div className="tutor-welcome"><h2>What would you like to learn?</h2><p>Choose a subject, ask a question, or share your working for feedback.</p></div>}
          {chat.data?.messages.map((message, index) => <article key={message.id || index} className={`tutor-message ${message.sender === 'STUDENT' ? 'learner' : 'assistant'}`}><strong>{message.sender === 'STUDENT' ? 'You' : 'EduRite Tutor'}</strong><TutorMarkdown content={message.message} />{message.status === 'FAILED' && <p role="status">Response failed. <button disabled={busy} onClick={() => send({ question: message.message, key: message.clientMessageId || crypto.randomUUID() })}>Retry response</button></p>}</article>)}
          {busy && <p role="status" className="tutor-responding">EduRite Tutor is responding…</p>}
        </div>
        <form className="tutor-composer" onSubmit={e => { e.preventDefault(); void send(); }}>
          {error && <p role="alert">{error} <button type="button" disabled={busy} onClick={() => send()}>Retry</button></p>}
          <textarea aria-label="Message EduRite Tutor" placeholder="Ask a question or share your answer…" value={draft} maxLength={5000} disabled={busy} rows={3} onChange={e => changeDraft(e.target.value)} onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); void send(); } }} />
          <div><small>Enter to send · Shift+Enter for a new line</small><button disabled={busy || !draft.trim() || (!!id && !chat.data)}>{busy ? 'Responding…' : 'Send'}</button></div>
        </form>
      </div>
    </div>
  </section>;
}
