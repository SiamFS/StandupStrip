"use client";

import { useEffect, useState } from "react";
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/Button";
import { Label } from "@/components/ui/Label";
import { Textarea } from "@/components/ui/textarea";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { BlockerResponse } from "@/lib/types";
import { toast } from "sonner";

const MAX_NOTE_LENGTH = 500;

interface ResolveBlockerDialogProps {
    blocker: BlockerResponse | null;
    onClose: () => void;
    onResolved: (blocker: BlockerResponse) => void;
}

export function ResolveBlockerDialog({ blocker, onClose, onResolved }: ResolveBlockerDialogProps) {
    const [note, setNote] = useState("");
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        setNote("");
        setSaving(false);
    }, [blocker?.id]);

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!blocker || saving) {
            return;
        }
        setSaving(true);
        try {
            const updated = await ApiClient.post<BlockerResponse>(
                ENDPOINTS.BLOCKERS.RESOLVE(blocker.id),
                { note }
            );
            toast.success("Blocker resolved");
            onResolved(updated);
        } catch (error: unknown) {
            const message = error instanceof Error ? error.message : "Failed to resolve blocker";
            toast.error(message);
        } finally {
            setSaving(false);
        }
    };

    return (
        <Dialog
            open={!!blocker}
            onOpenChange={(open) => {
                if (!open && !saving) {
                    onClose();
                }
            }}
        >
            <DialogContent className="sm:max-w-lg">
                <form onSubmit={handleSubmit} className="space-y-4">
                    <DialogHeader>
                        <DialogTitle>Mark blocker resolved</DialogTitle>
                        <DialogDescription>
                            This blocker will move to the resolved list. You can reopen it later.
                        </DialogDescription>
                    </DialogHeader>

                    {blocker && (
                        <blockquote className="border-l-2 border-muted pl-3 text-sm text-muted-foreground whitespace-pre-wrap break-words">
                            {blocker.text}
                        </blockquote>
                    )}

                    <div className="space-y-2">
                        <div className="flex justify-between">
                            <Label htmlFor="resolutionNote">Resolution note (optional)</Label>
                            <span className="text-xs text-muted-foreground">
                                {note.length}/{MAX_NOTE_LENGTH}
                            </span>
                        </div>
                        <Textarea
                            id="resolutionNote"
                            value={note}
                            onChange={(e) => setNote(e.target.value)}
                            maxLength={MAX_NOTE_LENGTH}
                            placeholder="How was it fixed?"
                            className="min-h-[80px]"
                            disabled={saving}
                        />
                    </div>

                    <DialogFooter className="gap-2">
                        <Button type="button" variant="outline" onClick={onClose} disabled={saving}>
                            Cancel
                        </Button>
                        <Button type="submit" disabled={saving}>
                            {saving ? "Resolving..." : "Mark resolved"}
                        </Button>
                    </DialogFooter>
                </form>
            </DialogContent>
        </Dialog>
    );
}
