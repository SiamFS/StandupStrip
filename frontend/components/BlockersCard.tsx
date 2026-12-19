"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { Card, CardContent, CardFooter, CardHeader, CardTitle } from "@/components/ui/Card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/Button";
import { LoadingSpinner } from "@/components/ui/LoadingSpinner";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { BlockerResponse } from "@/lib/types";
import { formatBlockerAge } from "@/lib/blockers";
import { AlertCircle } from "lucide-react";

interface BlockersCardProps {
    teamId: number;
    refreshKey?: number;
}

export function BlockersCard({ teamId, refreshKey }: BlockersCardProps) {
    const [blockers, setBlockers] = useState<BlockerResponse[]>([]);
    const [loading, setLoading] = useState(true);
    const [failed, setFailed] = useState(false);

    useEffect(() => {
        let cancelled = false;
        const load = async () => {
            setLoading(true);
            setFailed(false);
            try {
                const data = await ApiClient.get<BlockerResponse[]>(
                    ENDPOINTS.BLOCKERS.LIST(teamId, "OPEN")
                );
                if (!cancelled) {
                    setBlockers(data);
                }
            } catch {
                if (!cancelled) {
                    setBlockers([]);
                    setFailed(true);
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
    }, [teamId, refreshKey]);

    return (
        <Card className="h-fit hover:shadow-lg transition-shadow">
            <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-2 px-4 sm:px-6">
                <CardTitle className="text-lg font-medium">Open blockers</CardTitle>
                <div className="flex items-center gap-2">
                    {!loading && !failed && (
                        <Badge className="border-transparent bg-amber-100 text-amber-800 hover:bg-amber-100">
                            {blockers.length}
                        </Badge>
                    )}
                    <AlertCircle className="h-4 w-4 text-muted-foreground" />
                </div>
            </CardHeader>
            <CardContent className="pt-4 px-4 sm:px-6">
                {loading ? (
                    <div className="py-2">
                        <LoadingSpinner size="sm" />
                    </div>
                ) : failed ? (
                    <p className="text-sm text-muted-foreground">Couldn&apos;t load blockers.</p>
                ) : blockers.length === 0 ? (
                    <p className="text-sm text-muted-foreground">No open blockers.</p>
                ) : (
                    <div className="space-y-3">
                        {blockers.slice(0, 3).map((blocker) => (
                            <div key={blocker.id} className="space-y-1">
                                <p className="text-sm line-clamp-2 break-words">{blocker.text}</p>
                                <p className="text-xs text-muted-foreground">
                                    {blocker.reportedByName} · {formatBlockerAge(blocker.ageDays)}
                                </p>
                            </div>
                        ))}
                    </div>
                )}
            </CardContent>
            <CardFooter className="px-4 sm:px-6">
                <Link href={`/teams/${teamId}/blockers`} className="w-full">
                    <Button variant="outline" className="w-full">
                        Open the blocker board
                    </Button>
                </Link>
            </CardFooter>
        </Card>
    );
}
