"use client";

import { useState } from "react";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/Button";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { BlockerResponse } from "@/lib/types";
import { formatBlockerAge } from "@/lib/blockers";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import { CheckCircle2, RotateCcw } from "lucide-react";

interface BlockerItemProps {
    blocker: BlockerResponse;
    canChange: boolean;
    onResolveClick: (blocker: BlockerResponse) => void;
    onChanged: (blocker: BlockerResponse) => void;
}

function formatDate(value: string): string {
    const date = /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString();
}

export function BlockerItem({ blocker, canChange, onResolveClick, onChanged }: BlockerItemProps) {
    const [reopening, setReopening] = useState(false);
    const isOpen = blocker.status === "OPEN";
    const isOld = isOpen && blocker.ageDays >= 3;

    const handleReopen = async () => {
        setReopening(true);
        try {
            const updated = await ApiClient.post<BlockerResponse>(
                ENDPOINTS.BLOCKERS.REOPEN(blocker.id),
                {}
            );
            toast.success("Blocker reopened");
            onChanged(updated);
        } catch (error: unknown) {
            const message = error instanceof Error ? error.message : "Failed to reopen blocker";
            toast.error(message);
        } finally {
            setReopening(false);
        }
    };

    return (
        <div id={`blocker-${blocker.id}`} className="scroll-mt-24 space-y-3 py-4">
            <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                    <Avatar className="h-9 w-9 flex-shrink-0">
                        <AvatarFallback className="bg-primary/20 text-primary font-medium text-sm">
                            {blocker.reportedByName.charAt(0).toUpperCase()}
                        </AvatarFallback>
                    </Avatar>
                    <div className="min-w-0">
                        <p className="text-sm font-medium leading-none truncate">{blocker.reportedByName}</p>
                        <p className="mt-1 text-xs text-muted-foreground">
                            Reported {formatDate(blocker.reportedOn)}
                        </p>
                    </div>
                </div>
                <div className="flex flex-wrap items-center justify-end gap-2 flex-shrink-0">
                    {isOpen ? (
                        <>
                            <Badge className="border-transparent bg-amber-100 text-amber-800 hover:bg-amber-100">
                                Open
                            </Badge>
                            <Badge
                                className={cn(
                                    "border-transparent",
                                    isOld
                                        ? "bg-amber-100 text-amber-800 hover:bg-amber-100"
                                        : "bg-muted text-muted-foreground hover:bg-muted"
                                )}
                            >
                                {formatBlockerAge(blocker.ageDays)}
                            </Badge>
                        </>
                    ) : (
                        <Badge className="border-transparent bg-green-100 text-green-800 hover:bg-green-100">
                            Resolved
                        </Badge>
                    )}
                </div>
            </div>

            <p className="text-sm whitespace-pre-wrap break-words">{blocker.text}</p>

            {!isOpen && (
                <div className="space-y-1 text-xs text-muted-foreground">
                    <p>
                        Resolved by {blocker.resolvedByName ?? "Former member"}
                        {blocker.resolvedAt ? ` on ${formatDate(blocker.resolvedAt)}` : ""}
                    </p>
                    {blocker.resolutionNote && (
                        <p className="whitespace-pre-wrap break-words">
                            <span className="font-medium">Note:</span> {blocker.resolutionNote}
                        </p>
                    )}
                </div>
            )}

            {canChange && (
                <div>
                    {isOpen ? (
                        <Button variant="outline" size="sm" onClick={() => onResolveClick(blocker)}>
                            <CheckCircle2 className="h-4 w-4" /> Resolve
                        </Button>
                    ) : (
                        <Button variant="outline" size="sm" onClick={handleReopen} disabled={reopening}>
                            <RotateCcw className="h-4 w-4" /> {reopening ? "Reopening..." : "Reopen"}
                        </Button>
                    )}
                </div>
            )}
        </div>
    );
}
