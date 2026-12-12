import React, { useEffect, useId, useMemo, useRef, useState } from "react";
import type {
  BrainstormSession,
  CreativeSkill,
  IdeaCard,
  ThemeMode,
} from "../types/deck";
import { NativeDialog } from "./NativeDialog";
import { PxCommandIcon, PxSearchIcon } from "./PixelIcons";

export interface CommandPaletteDialogProps {
  open: boolean;
  onClose: () => void;
  sessions: BrainstormSession[];
  activeSessionId: string;
  skills: CreativeSkill[];
  activeSkillId: string;
  cards: IdeaCard[];
  theme: ThemeMode;
  overclockActive: boolean;
  onSelectSession: (sessionId: string) => void;
  onCreateSession: () => void;
  onSelectSkill: (skill: CreativeSkill) => void;
  onJumpToCard: (cardId: string) => void;
  onOpenManualIdea: () => void;
  onOpenOptions: () => void;
  onOpenExportMarkdown: () => void;
  onDownloadBackup: () => void;
  onToggleTheme: () => void;
  onToggleOverclock: () => void;
}

interface PaletteItem {
  id: string;
  group: "Actions" | "Sessions" | "Skills" | "Ideas";
  label: string;
  meta: string;
  keywords: string;
  badge?: string;
  run: () => void;
}

export const CommandPaletteDialog: React.FC<CommandPaletteDialogProps> = ({
  open,
  onClose,
  sessions,
  activeSessionId,
  skills,
  activeSkillId,
  cards,
  theme,
  overclockActive,
  onSelectSession,
  onCreateSession,
  onSelectSkill,
  onJumpToCard,
  onOpenManualIdea,
  onOpenOptions,
  onOpenExportMarkdown,
  onDownloadBackup,
  onToggleTheme,
  onToggleOverclock,
}) => {
  const titleId = useId();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [query, setQuery] = useState("");
  const [selectedIndex, setSelectedIndex] = useState(0);

  useEffect(() => {
    if (!open) return;
    setQuery("");
    setSelectedIndex(0);
    const frame = window.requestAnimationFrame(() => {
      inputRef.current?.focus();
    });
    return () => window.cancelAnimationFrame(frame);
  }, [open]);

  const allItems = useMemo<PaletteItem[]>(() => {
    const qLower = query.trim().toLowerCase();
    const revealOverclock =
      overclockActive ||
      qLower.includes("overclock") ||
      qLower.includes("cartridge") ||
      qLower.includes("blow") ||
      qLower.includes("gremlin") ||
      qLower.includes("konami");

    const actions: PaletteItem[] = [
      {
        id: "act_add_idea",
        group: "Actions",
        label: "Add Manual Idea",
        meta: "Write a human idea card directly",
        keywords: "new manual human card create n",
        badge: "N",
        run: onOpenManualIdea,
      },
      {
        id: "act_new_session",
        group: "Actions",
        label: "New Brainstorm Session",
        meta: "Start a fresh idea deck",
        keywords: "session folder workspace create new",
        run: onCreateSession,
      },
      {
        id: "act_theme",
        group: "Actions",
        label: theme === "dark" ? "Switch to Light Mode" : "Switch to Dark Mode",
        meta:
          theme === "dark"
            ? "Daylight technical blueprint palette"
            : "Midnight cyber-deck palette",
        keywords: "theme dark light mode appearance color",
        run: onToggleTheme,
      },
      {
        id: "act_options",
        group: "Actions",
        label: "Open Deck Options & Backups",
        meta: "AI engine, theme, PWA install, JSON import/export",
        keywords: "options settings api key openrouter gemini import backup",
        run: onOpenOptions,
      },
      {
        id: "act_export_md",
        group: "Actions",
        label: "Export Session to Markdown",
        meta: "Copy or save the current tree as .md",
        keywords: "export markdown md download share",
        run: onOpenExportMarkdown,
      },
      {
        id: "act_backup_json",
        group: "Actions",
        label: "Download JSON Backup",
        meta: "Export all sessions & custom skills (no keys)",
        keywords: "backup json save export archive",
        run: onDownloadBackup,
      },
    ];

    if (revealOverclock) {
      actions.push({
        id: "act_overclock",
        group: "Actions",
        label: overclockActive
          ? "Cool Down Overclock Mode"
          : "Blow Cartridge Dust (Overclock)",
        meta: overclockActive
          ? "Return hardware clock to nominal & stow [CHAOS_GREMLIN]"
          : "Unlock secret [CHAOS_GREMLIN] cartridge",
        keywords: "overclock cartridge blow gremlin easter egg konami secret",
        badge: "⚡",
        run: onToggleOverclock,
      });
    }

    const skillItems: PaletteItem[] = skills.map((skill) => ({
      id: `skill_${skill.id}`,
      group: "Skills",
      label: `Equip ${skill.name}`,
      meta: skill.subtitle,
      keywords: `skill cartridge ${skill.badge} ${skill.name} ${skill.subtitle}`,
      badge: skill.id === activeSkillId ? "ACTIVE" : skill.badge,
      run: () => onSelectSkill(skill),
    }));

    const sessionItems: PaletteItem[] = sessions.map((session) => ({
      id: `sess_${session.id}`,
      group: "Sessions",
      label: session.title,
      meta: `${session.cards.length} ideas · ${session.graveyard.length} banished`,
      keywords: `session switch deck ${session.title} ${session.seedPrompt}`,
      badge: session.id === activeSessionId ? "CURRENT" : "DECK",
      run: () => onSelectSession(session.id),
    }));

    const cardItems: PaletteItem[] = cards.slice(0, 60).map((card) => ({
      id: `card_${card.id}`,
      group: "Ideas",
      label: card.title,
      meta: card.summary,
      keywords: `idea card jump ${card.title} ${card.summary} ${card.tags.join(" ")} ${card.skillBadge}`,
      badge: card.starred ? "★" : card.skillBadge,
      run: () => onJumpToCard(card.id),
    }));

    return [...actions, ...skillItems, ...sessionItems, ...cardItems];
  }, [
    query,
    overclockActive,
    theme,
    skills,
    activeSkillId,
    sessions,
    activeSessionId,
    cards,
    onOpenManualIdea,
    onCreateSession,
    onToggleTheme,
    onOpenOptions,
    onOpenExportMarkdown,
    onDownloadBackup,
    onToggleOverclock,
    onSelectSkill,
    onSelectSession,
    onJumpToCard,
  ]);

  const filteredItems = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) {
      // Compact default view: all actions + sessions + skills + first 6 ideas
      return allItems.filter(
        (item, idx) => item.group !== "Ideas" || idx < allItems.length
      ).slice(0, 22);
    }
    const tokens = q.split(/\s+/).filter(Boolean);
    return allItems
      .filter((item) => {
        const hay = `${item.label} ${item.meta} ${item.keywords} ${item.group}`.toLowerCase();
        return tokens.every((tok) => hay.includes(tok));
      })
      .slice(0, 24);
  }, [allItems, query]);

  useEffect(() => {
    setSelectedIndex(0);
  }, [query]);

  const clampedIndex = Math.min(
    selectedIndex,
    Math.max(0, filteredItems.length - 1)
  );

  const executeItem = (item: PaletteItem | undefined) => {
    if (!item) return;
    onClose();
    item.run();
  };

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setSelectedIndex((prev) =>
        filteredItems.length === 0 ? 0 : (prev + 1) % filteredItems.length
      );
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setSelectedIndex((prev) =>
        filteredItems.length === 0
          ? 0
          : (prev - 1 + filteredItems.length) % filteredItems.length
      );
    } else if (e.key === "Enter") {
      e.preventDefault();
      executeItem(filteredItems[clampedIndex]);
    }
  };

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      maxWidthClass="max-w-[560px]"
      ariaLabelledBy={titleId}
    >
      <div className="flex flex-col" onKeyDown={handleKeyDown}>
        <div className="mb-[10px] flex items-center justify-between gap-[8px]">
          <div className="flex items-center gap-[8px]">
            <PxCommandIcon size={15} color="var(--deck-cyan)" />
            <h2
              id={titleId}
              className="font-mono text-[13px] font-bold tracking-[0.04em] text-[var(--deck-cyan)]"
            >
              COMMAND DECK
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="px-chip-idle cursor-pointer px-[9px] py-[4px] font-mono text-[10px] font-bold text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
          >
            Esc
          </button>
        </div>

        <div className="relative mb-[10px]">
          <PxSearchIcon
            size={13}
            color="var(--deck-cyan)"
            className="pointer-events-none absolute top-1/2 left-[10px] -translate-y-1/2"
          />
          <input
            ref={inputRef}
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            aria-label="Filter commands, sessions, skills, or ideas"
            placeholder="Type a command, session, skill, or idea..."
            className="px-terminal-input h-[38px] w-full pr-[10px] pl-[32px] font-mono text-[12px]"
          />
        </div>

        <div
          role="listbox"
          aria-label="Command results"
          className="max-h-[340px] space-y-[4px] overflow-y-auto pr-[2px]"
        >
          {filteredItems.length === 0 ? (
            <div className="border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] px-[12px] py-[16px] text-center font-mono text-[11px] text-[var(--deck-text-muted)]">
              No matching commands or ideas.
            </div>
          ) : (
            filteredItems.map((item, idx) => {
              const active = idx === clampedIndex;
              const prevGroup = idx > 0 ? filteredItems[idx - 1].group : null;
              const showGroupHeader = item.group !== prevGroup;

              return (
                <React.Fragment key={item.id}>
                  {showGroupHeader && (
                    <div className="pt-[6px] pb-[2px] font-mono text-[10px] font-bold tracking-[0.06em] uppercase text-[var(--deck-text-faint)]">
                      {item.group}
                    </div>
                  )}
                  <button
                    type="button"
                    role="option"
                    aria-selected={active}
                    onMouseEnter={() => setSelectedIndex(idx)}
                    onClick={() => executeItem(item)}
                    className={`flex w-full cursor-pointer items-center justify-between gap-[10px] px-[10px] py-[8px] text-left transition-colors ${
                      active
                        ? "px-chip-active"
                        : "border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] text-[var(--deck-text)] hover:border-[var(--deck-border-strong)]"
                    }`}
                  >
                    <div className="min-w-0 flex-1">
                      <div className="truncate font-mono text-[12px] font-bold">
                        {item.label}
                      </div>
                      <div className="truncate text-[11px] opacity-75">
                        {item.meta}
                      </div>
                    </div>
                    {item.badge && (
                      <span className="shrink-0 border border-[var(--deck-border-strong)] bg-[var(--deck-panel)] px-[6px] py-[2px] font-mono text-[10px] font-bold text-[var(--deck-text-muted)]">
                        {item.badge}
                      </span>
                    )}
                  </button>
                </React.Fragment>
              );
            })
          )}
        </div>

        {/* Desktop Keyboard Shortcuts Legend */}
        <div className="mt-[12px] flex flex-wrap items-center gap-x-[10px] gap-y-[4px] border-t border-[var(--deck-border)] pt-[10px] font-mono text-[10px] text-[var(--deck-text-faint)]">
          <span>
            <strong className="text-[var(--deck-text-muted)]">J/K</strong> Focus
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">B</strong> Branch
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">S</strong> Star
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">X</strong> Splice
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">C</strong> Collapse
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">/</strong> Search
          </span>
          <span>
            <strong className="text-[var(--deck-text-muted)]">N</strong> Add Idea
          </span>
        </div>
      </div>
    </NativeDialog>
  );
};
