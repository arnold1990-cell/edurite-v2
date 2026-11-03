import { useEffect, useMemo, useState } from 'react';
import { cn } from '@/lib/cn';

interface InstitutionLogoProps {
  src?: string | null;
  institutionName: string;
  abbreviation?: string | null;
  size?: number;
  mobileSize?: number;
  className?: string;
}

const getInitials = (value: string) => value
  .split(/\s+/)
  .filter(Boolean)
  .slice(0, 2)
  .map((part) => part[0]?.toUpperCase() ?? '')
  .join('') || value.slice(0, 2).toUpperCase();

const trimWhitespaceStyle = (image: HTMLImageElement) => {
  try {
    const width = image.naturalWidth;
    const height = image.naturalHeight;
    if (!width || !height || width > 4096 || height > 4096) return null;
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    if (!context) return null;
    context.drawImage(image, 0, 0);
    const { data } = context.getImageData(0, 0, width, height);
    let left = width;
    let right = -1;
    let top = height;
    let bottom = -1;
    for (let y = 0; y < height; y += 1) {
      for (let x = 0; x < width; x += 1) {
        const index = (y * width + x) * 4;
        const alpha = data[index + 3];
        const red = data[index];
        const green = data[index + 1];
        const blue = data[index + 2];
        const isVisible = alpha > 18 && !(red > 245 && green > 245 && blue > 245);
        if (!isVisible) continue;
        if (x < left) left = x;
        if (x > right) right = x;
        if (y < top) top = y;
        if (y > bottom) bottom = y;
      }
    }
    if (right < left || bottom < top) return null;
    const contentWidth = Math.max(1, right - left + 1);
    const contentHeight = Math.max(1, bottom - top + 1);
    const xCenter = ((left + right + 1) / 2 / width) * 100;
    const yCenter = ((top + bottom + 1) / 2 / height) * 100;
    const fillRatio = Math.min(contentWidth / width, contentHeight / height);
    if (fillRatio >= 0.74) return null;
    const fitScale = Math.min(width / contentWidth, height / contentHeight);
    const zoom = Math.min(2.4, Math.max(1, fitScale * 0.92));
    return { objectPosition: `${xCenter}% ${yCenter}%`, transform: `scale(${zoom})` };
  } catch {
    return null;
  }
};

export const InstitutionLogo = ({ src, institutionName, abbreviation, size = 72, mobileSize, className }: InstitutionLogoProps) => {
  const [failed, setFailed] = useState(false);
  const [trimStyle, setTrimStyle] = useState<{ objectPosition: string; transform: string } | null>(null);
  const [isMobile, setIsMobile] = useState(() => (typeof window === 'undefined' ? false : window.matchMedia('(max-width: 640px)').matches));
  const fallback = useMemo(() => (abbreviation?.trim() || getInitials(institutionName.trim() || 'ED')), [abbreviation, institutionName]);
  const resolvedSrc = src?.trim();
  const isVectorLogo = resolvedSrc?.toLowerCase().includes('.svg');
  const showImage = Boolean(resolvedSrc) && !failed;
  const effectiveSize = isMobile && mobileSize ? mobileSize : size;

  useEffect(() => {
    setFailed(false);
    setTrimStyle(null);
  }, [resolvedSrc]);

  useEffect(() => {
    if (typeof window === 'undefined') return undefined;
    const media = window.matchMedia('(max-width: 640px)');
    const onChange = () => setIsMobile(media.matches);
    onChange();
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, []);

  return (
    <div
      className={cn(
        'relative flex shrink-0 items-center justify-center overflow-hidden border border-slate-200/80 bg-white text-slate-600',
        className,
      )}
      style={{ width: effectiveSize, height: effectiveSize, minWidth: effectiveSize, minHeight: effectiveSize, borderRadius: 14 }}
    >
      {showImage ? (
        <img
          src={resolvedSrc}
          alt={`${institutionName} logo`}
          className="h-full w-full object-contain"
          style={trimStyle ? { objectPosition: trimStyle.objectPosition, transform: trimStyle.transform } : undefined}
          loading="lazy"
          decoding="async"
          onLoad={(event) => {
            const image = event.currentTarget;
            if (!isVectorLogo && Math.min(image.naturalWidth || 0, image.naturalHeight || 0) < 56) {
              setFailed(true);
              return;
            }
            setTrimStyle(trimWhitespaceStyle(image));
          }}
          onError={() => setFailed(true)}
        />
      ) : (
        <span className="max-w-full overflow-hidden text-ellipsis whitespace-nowrap px-2 text-center text-[12px] font-semibold uppercase leading-none tracking-[0.04em] text-slate-500">
          {fallback}
        </span>
      )}
    </div>
  );
};
