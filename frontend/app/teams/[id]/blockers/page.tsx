"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import Layout from "@/components/Layout";
import { Button } from "@/components/ui/Button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/Card";
import { LoadingSpinner } from "@/components/ui/LoadingSpinner";
import { ErrorDisplay } from "@/components/ui/ErrorDisplay";
import { BlockerItem } from "@/components/BlockerItem";
import { ResolveBlockerDialog } from "@/components/ResolveBlockerDialog";
import { ArrowLeft, CheckCircle2, Layers } from "lucide-react";
import { toast } from "sonner";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { useAuth } from "@/context/AuthContext";
import { Team, BlockerResponse, BlockerThemesResponse } from "@/lib/types";
import { canChangeBlocker } from "@/lib/blockers";
import { formatAiModel } from "@/lib/ai";
import { cn } from "@/lib/utils";

type BlockerTab = "open" | "resolved";

function formatDateTime(value: string): string {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function openBlockerCompare(a: BlockerResponse, b: BlockerResponse): number {
    const byDate = a.reportedOn.localeCompare(b.reportedOn);
    return byDate !== 0 ? byDate : a.id - b.id;
}

export default function BlockersPage() {
    const { user, isLoading: authLoading } = useAuth();
    const params = useParams();
    const router = useRouter();
    const teamId = Number(params.id);

    const [team, setTeam] = useState<Team | null>(null);
    const [loading, setLoading] = useState(true);
    const [teamNotFound, setTeamNotFound] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);

    const [activeTab, setActiveTab] = useState<BlockerTab>("open");
    const [openBlockers, setOpenBlockers] = useState<BlockerResponse[]>([]);
    const [listError, setListError] = useState<string | null>(null);

    const [resolvedBlockers, setResolvedBlockers] = useState<BlockerResponse[]>([]);
    const [resolvedLoaded, setResolvedLoaded] = useState(false);
    const [resolvedLoading, setResolvedLoading] = useState(false);
    const [resolvedError, setResolvedError] = useState<string | null>(null);

    const [report, setReport] = useState<BlockerThemesResponse | null>(null);
    const [refreshing, setRefreshing] = useState(false);
    const [groupAttempted, setGroupAttempted] = useState(false);
    const [secondsLeft, setSecondsLeft] = useState(0);
    const [resolveTarget, setResolveTarget] = useState<BlockerResponse | null>(null);

    useEffect(() => {
        if (!authLoading && !user) {
            router.push("/login");
        }
    }, [authLoading, user, router]);

    useEffect(() => {
        if (authLoading || !user) {
            return;
        }
        if (!Number.isFinite(teamId)) {
            setTeamNotFound(true);
            setLoading(false);
            return;
        }
        let cancelled = false;
        const load = async () => {
            setLoading(true);
            setTeamNotFound(false);
            setListError(null);
            try {
                const teamData = await ApiClient.get<Team>(ENDPOINTS.TEAMS.GET_BY_ID(teamId));
                if (cancelled) {
                    return;
                }
                setTeam(teamData);
                try {
                    const openData = await ApiClient.get<BlockerResponse[]>(
                        ENDPOINTS.BLOCKERS.LIST(teamId, "OPEN")
                    );
                    if (!cancelled) {
                        setOpenBlockers(openData);
                    }
                } catch (error: unknown) {
                    if (!cancelled) {
                        setOpenBlockers([]);
                        setListError(
                            error instanceof Error ? error.message : "Failed to load blockers"
                        );
                    }
                }
                try {
                    const themes = await ApiClient.get<BlockerThemesResponse>(
                        ENDPOINTS.BLOCKERS.THEMES(teamId)
                    );
                    if (!cancelled) {
                        setReport(themes);
                    }
                } catch {
                    // The blocker lists stay usable without the cached theme report.
                }
            } catch {
                if (!cancelled) {
                    setTeam(null);
                    setTeamNotFound(true);
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        };
        load();
        return () => {
            cancelled = true;
        };
    }, [authLoading, user, teamId, reloadKey]);

    const nextRefreshAt = report?.nextRefreshAt ?? null;

    useEffect(() => {
        if (!nextRefreshAt) {
            setSecondsLeft(0);
            return;
        }
        const target = new Date(nextRefreshAt).getTime();
        if (Number.isNaN(target)) {
            setSecondsLeft(0);
            return;
        }
        const update = () => {
            const left = Math.max(0, Math.ceil((target - Date.now()) / 1000));
            setSecondsLeft(left);
            return left;
        };
        update();
        if (target <= Date.now()) {
            return;
        }
        const interval = window.setInterval(() => {
            if (update() <= 0) {
                window.clearInterval(interval);
            }
        }, 1000);
        return () => window.clearInterval(interval);
    }, [nextRefreshAt]);

    const refreshThemes = async () => {
        try {
            const themes = await ApiClient.get<BlockerThemesResponse>(
                ENDPOINTS.BLOCKERS.THEMES(teamId)
            );
            setReport(themes);
        } catch {
            // Keep the previous report when the GET fails.
        }
    };

    const loadResolved = async () => {
        setResolvedLoading(true);
        setResolvedError(null);
        try {
            const data = await ApiClient.get<BlockerResponse[]>(
                ENDPOINTS.BLOCKERS.LIST(teamId, "RESOLVED")
            );
            setResolvedBlockers(data);
            setResolvedLoaded(true);
        } catch (error: unknown) {
            setResolvedError(
                error instanceof Error ? error.message : "Failed to load resolved blockers"
            );
        } finally {
            setResolvedLoading(false);
        }
    };

    const handleTabChange = (tab: BlockerTab) => {
        setActiveTab(tab);
        if (tab === "resolved" && !resolvedLoaded && !resolvedLoading) {
            loadResolved();
        }
    };

    const handleGroup = async () => {
        setRefreshing(true);
        try {
            const data = await ApiClient.post<BlockerThemesResponse>(
                ENDPOINTS.BLOCKERS.THEMES(teamId),
                {}
            );
            setReport(data);
            setGroupAttempted(true);
        } catch (error: unknown) {
            const message = error instanceof Error ? error.message : "Failed to group blockers";
            toast.error(message);
        } finally {
            setRefreshing(false);
        }
    };

    const handleResolved = (updated: BlockerResponse) => {
        setResolveTarget(null);
        setOpenBlockers((prev) => prev.filter((b) => b.id !== updated.id));
        if (resolvedLoaded) {
            setResolvedBlockers((prev) => [updated, ...prev.filter((b) => b.id !== updated.id)]);
        }
        refreshThemes();
    };

    const handleReopened = (updated: BlockerResponse) => {
        setResolvedBlockers((prev) => prev.filter((b) => b.id !== updated.id));
        setOpenBlockers((prev) => {
            if (prev.some((b) => b.id === updated.id)) {
                return prev;
            }
            return [...prev, updated].sort(openBlockerCompare);
        });
        refreshThemes();
    };

    if (authLoading || !user) {
        return (
            <Layout>
                <div className="flex h-[60vh] items-center justify-center">
                    <LoadingSpinner message={authLoading ? "Loading..." : "Redirecting to login..."} />
                </div>
            </Layout>
        );
    }

    if (loading) {
        return (
            <Layout>
                <div className="flex h-[60vh] items-center justify-center">
                    <LoadingSpinner message="Loading blockers..." />
                </div>
            </Layout>
        );
    }

    if (teamNotFound || !team) {
        return (
            <Layout>
                <div className="flex h-[60vh] flex-col items-center justify-center">
                    <div className="text-center">
                        <h2 className="text-2xl font-bold text-foreground mb-2">Team not found</h2>
                        <p className="text-muted-foreground mb-4">
                            The team you&apos;re looking for doesn&apos;t exist or you don&apos;t have access.
                        </p>
                        <Link href="/teams">
                            <Button>Back to teams</Button>
                        </Link>
                    </div>
                </div>
            </Layout>
        );
    }

    const themes = report?.themes ?? [];
    const hasReport = report !== null && report.generatedAt !== null;
    const groupingDisabled = refreshing || openBlockers.length === 0 || secondsLeft > 0;
    const modelLabel = report ? formatAiModel(report.aiModel).replace(/^Generated by /, "") : "";
    const groupingUnavailable =
        report !== null &&
        !report.aiAvailable &&
        (groupAttempted || report.generatedAt !== null);

    return (
        <Layout>
            <div className="max-w-4xl mx-auto space-y-6">
                <div className="space-y-1">
                    <Link
                        href={`/teams/${teamId}`}
                        className="inline-flex items-center text-sm text-muted-foreground hover:text-foreground transition-colors"
                    >
                        <ArrowLeft className="h-4 w-4 mr-1" /> {team.name}
                    </Link>
                    <h1 className="text-2xl sm:text-3xl font-bold tracking-tight">Blockers</h1>
                    <p className="text-sm text-muted-foreground">
                        Blockers reported in standups, open until someone marks them resolved.
                    </p>
                </div>

                <div className="inline-flex rounded-md border bg-muted p-1">
                    <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        onClick={() => handleTabChange("open")}
                        className={cn(
                            "rounded-sm",
                            activeTab === "open"
                                ? "bg-background text-foreground shadow-sm hover:bg-background"
                                : "text-muted-foreground hover:text-foreground"
                        )}
                    >
                        Open ({openBlockers.length})
                    </Button>
                    <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        onClick={() => handleTabChange("resolved")}
                        className={cn(
                            "rounded-sm",
                            activeTab === "resolved"
                                ? "bg-background text-foreground shadow-sm hover:bg-background"
                                : "text-muted-foreground hover:text-foreground"
                        )}
                    >
                        Resolved (last 30 days)
                    </Button>
                </div>

                {activeTab === "open" && (
                    <div className="space-y-6">
                        <section className="space-y-4">
                            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                                <div>
                                    <h2 className="text-lg font-medium">Group by theme</h2>
                                    <p className="text-sm text-muted-foreground">
                                        Let AI find repeated problems across the open blockers.
                                    </p>
                                </div>
                                <div className="flex flex-col gap-1 sm:items-end">
                                    <Button
                                        type="button"
                                        variant="outline"
                                        size="sm"
                                        onClick={handleGroup}
                                        disabled={groupingDisabled}
                                        className="w-full sm:w-auto"
                                    >
                                        {refreshing ? (
                                            <Layers className="h-4 w-4 animate-spin" />
                                        ) : (
                                            <Layers className="h-4 w-4" />
                                        )}
                                        {refreshing
                                            ? "Grouping..."
                                            : hasReport
                                                ? "Regroup"
                                                : "Group by theme"}
                                    </Button>
                                    {secondsLeft > 0 && openBlockers.length > 0 && (
                                        <span className="text-xs text-muted-foreground">
                                            You can regroup in {secondsLeft}s
                                        </span>
                                    )}
                                </div>
                            </div>

                            {themes.length > 0 && report && (
                                <div className="space-y-2">
                                    <div className="grid gap-4 sm:grid-cols-2">
                                        {themes.map((theme, index) => (
                                            <Card
                                                key={`${theme.title}-${index}`}
                                                className="hover:shadow-lg transition-shadow"
                                            >
                                                <CardHeader className="pb-2">
                                                    <CardTitle className="text-base">
                                                        {theme.title}
                                                    </CardTitle>
                                                    <CardDescription>{theme.summary}</CardDescription>
                                                </CardHeader>
                                                <CardContent className="space-y-2">
                                                    <p className="text-xs font-medium text-muted-foreground">
                                                        {theme.blockerIds.length}{" "}
                                                        {theme.blockerIds.length === 1
                                                            ? "blocker"
                                                            : "blockers"}
                                                    </p>
                                                    <ul className="space-y-1">
                                                        {theme.blockerIds.map((id) => {
                                                            const blocker = openBlockers.find(
                                                                (b) => b.id === id
                                                            );
                                                            if (!blocker) {
                                                                return null;
                                                            }
                                                            return (
                                                                <li key={id}>
                                                                    <a
                                                                        href={`#blocker-${id}`}
                                                                        className="block truncate text-sm text-muted-foreground hover:text-foreground hover:underline"
                                                                    >
                                                                        {blocker.text}
                                                                    </a>
                                                                </li>
                                                            );
                                                        })}
                                                    </ul>
                                                </CardContent>
                                            </Card>
                                        ))}
                                    </div>
                                    <div className="space-y-1">
                                        <p className="text-xs text-muted-foreground">
                                            {modelLabel ? `Grouped by ${modelLabel}` : "Grouped"}
                                            {report.generatedAt
                                                ? ` at ${formatDateTime(report.generatedAt)}`
                                                : ""}
                                        </p>
                                        {report.stale && (
                                            <p className="text-xs text-amber-700">
                                                Blockers changed since this grouping.
                                            </p>
                                        )}
                                        {report.omittedCount > 0 && (
                                            <p className="text-xs text-muted-foreground">
                                                {report.omittedCount} older blockers were not included.
                                            </p>
                                        )}
                                    </div>
                                </div>
                            )}

                            {groupingUnavailable && (
                                <p className="text-sm text-muted-foreground">
                                    Grouping is unavailable right now. The list below has every open
                                    blocker.
                                </p>
                            )}
                        </section>

                        {listError ? (
                            <ErrorDisplay
                                title="Couldn't load blockers"
                                message={listError}
                                onRetry={() => setReloadKey((k) => k + 1)}
                            />
                        ) : openBlockers.length === 0 ? (
                            <div className="flex items-center justify-center gap-2 rounded-lg border bg-card px-4 py-8 text-sm text-muted-foreground">
                                <CheckCircle2 className="h-5 w-5 text-green-600" />
                                <span>No open blockers. Nice.</span>
                            </div>
                        ) : (
                            <div className="divide-y rounded-lg border bg-card">
                                {openBlockers.map((blocker) => (
                                    <div key={blocker.id} className="px-4 sm:px-6">
                                        <BlockerItem
                                            blocker={blocker}
                                            canChange={canChangeBlocker(
                                                blocker,
                                                user.id,
                                                team.ownerUserId
                                            )}
                                            onResolveClick={setResolveTarget}
                                            onChanged={handleReopened}
                                        />
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

                {activeTab === "resolved" && (
                    <div>
                        {resolvedLoading ? (
                            <div className="flex justify-center py-8">
                                <LoadingSpinner size="sm" />
                            </div>
                        ) : resolvedError ? (
                            <ErrorDisplay
                                title="Couldn't load resolved blockers"
                                message={resolvedError}
                                onRetry={loadResolved}
                            />
                        ) : resolvedBlockers.length === 0 ? (
                            <div className="rounded-lg border bg-card px-4 py-8 text-center text-sm text-muted-foreground">
                                Nothing resolved in the last 30 days.
                            </div>
                        ) : (
                            <div className="divide-y rounded-lg border bg-card">
                                {resolvedBlockers.map((blocker) => (
                                    <div key={blocker.id} className="px-4 sm:px-6">
                                        <BlockerItem
                                            blocker={blocker}
                                            canChange={canChangeBlocker(
                                                blocker,
                                                user.id,
                                                team.ownerUserId
                                            )}
                                            onResolveClick={setResolveTarget}
                                            onChanged={handleReopened}
                                        />
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}
            </div>

            <ResolveBlockerDialog
                blocker={resolveTarget}
                onClose={() => setResolveTarget(null)}
                onResolved={handleResolved}
            />
        </Layout>
    );
}
