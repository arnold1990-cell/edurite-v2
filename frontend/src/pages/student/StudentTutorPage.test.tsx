import { describe, it, expect } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { TutorMarkdown } from './StudentTutorPage';
import { studentSection, studentSections } from '@/components/student/StudentSectionNavigation';
import { studentRedirectTarget } from '@/routes/StudentRedirect';

describe('EduRite Tutor', () => {
  it('owns its navigation state and preserves old link context', () => {
    expect(studentSection('/student/tutor')).toBe('/student/tutor');
    expect(studentSections[studentSections.findIndex(s => s.label === 'Study Options') + 1].label).toBe('EduRite Tutor');
    expect(studentSections.find(s => s.label === 'Learning Resources')!.links.some(([label]) => label.includes('Tutor'))).toBe(false);
    expect(studentRedirectTarget('/student/tutor', '?topic=Quadratics&subject=MATHEMATICS')).toContain('topic=Quadratics');
  });
  it('renders math, code and lists without executing untrusted HTML or links', () => {
    const html = renderToStaticMarkup(<TutorMarkdown content={'1. Factor\n2. Check\n\n$x^2$\n\n```js\nconst n = 2;\n```\n\n<script>alert(1)</script>\n\n[bad](javascript:alert(1))'} />);
    expect(html).toContain('<ol>'); expect(html).toContain('katex'); expect(html).toContain('<pre>');
    expect(html).not.toContain('<script>'); expect(html).not.toContain('href="javascript:');
  });
});
