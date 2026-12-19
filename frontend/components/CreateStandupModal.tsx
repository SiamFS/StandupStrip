"use client";

import { useFormik } from "formik";
import * as Yup from "yup";
import {
    ResponsiveModal,
    ResponsiveModalDescription,
    ResponsiveModalFooter,
    ResponsiveModalHeader,
    ResponsiveModalTitle,
} from "@/components/ui/responsive-modal";
import { Button } from "@/components/ui/Button";
import { Label } from "@/components/ui/Label";
import { Textarea } from "@/components/ui/textarea";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { BlockerResponse } from "@/lib/types";
import { formatBlockerAge } from "@/lib/blockers";
import { useEffect, useState } from "react";
import { toast } from "sonner";

const CreateStandupSchema = Yup.object().shape({
    yesterdayText: Yup.string().max(2000, "Max 2000 characters").required("Required"),
    todayText: Yup.string().max(2000, "Max 2000 characters").required("Required"),
    blockersText: Yup.string().max(1000, "Max 1000 characters"),
});

interface CreateStandupModalProps {
    isOpen: boolean;
    onClose: () => void;
    onSuccess: () => void;
    teamId: number;
    currentUserId?: number;
}

export function CreateStandupModal({ isOpen, onClose, onSuccess, teamId, currentUserId }: CreateStandupModalProps) {
    const [error, setError] = useState<string | null>(null);
    const [myBlockers, setMyBlockers] = useState<BlockerResponse[]>([]);
    const [resolvingIds, setResolvingIds] = useState<Set<number>>(new Set());

    useEffect(() => {
        if (!isOpen || !currentUserId) {
            return;
        }
        let cancelled = false;
        const load = async () => {
            try {
                const data = await ApiClient.get<BlockerResponse[]>(
                    ENDPOINTS.BLOCKERS.LIST(teamId, "OPEN")
                );
                if (!cancelled) {
                    setMyBlockers(data.filter((b) => b.reportedByUserId === currentUserId));
                }
            } catch {
                // Silent: the standup form still works without the open-blocker list.
            }
        };
        setMyBlockers([]);
        load();
        return () => {
            cancelled = true;
        };
    }, [isOpen, teamId, currentUserId]);

    const handleResolveBlocker = async (blockerId: number) => {
        setResolvingIds((prev) => new Set(prev).add(blockerId));
        try {
            await ApiClient.post<BlockerResponse>(ENDPOINTS.BLOCKERS.RESOLVE(blockerId), {});
            setMyBlockers((prev) => prev.filter((b) => b.id !== blockerId));
            toast.success("Blocker resolved");
        } catch (err: unknown) {
            const message = err instanceof Error ? err.message : "Failed to resolve blocker";
            toast.error(message);
        } finally {
            setResolvingIds((prev) => {
                const next = new Set(prev);
                next.delete(blockerId);
                return next;
            });
        }
    };

    const formik = useFormik({
        initialValues: {
            yesterdayText: "",
            todayText: "",
            blockersText: "",
        },
        validationSchema: CreateStandupSchema,
        onSubmit: async (values, { resetForm }) => {
            setError(null);
            try {
                await ApiClient.post(ENDPOINTS.STANDUPS.CREATE(teamId), values);
                resetForm();
                toast.success("Standup submitted successfully!");
                onSuccess();
                onClose();
            } catch (err: unknown) {
                const message = err instanceof Error ? err.message : "Failed to submit standup";
                setError(message);
                toast.error(message);
            }
        },
    });

    const handleOpenChange = (open: boolean) => {
        if (!open) {
            formik.resetForm();
            setError(null);
            setMyBlockers([]);
            onClose();
        }
    };

    return (
        <ResponsiveModal open={isOpen} onOpenChange={handleOpenChange}>
            <ResponsiveModalHeader>
                <ResponsiveModalTitle>Submit Daily Standup</ResponsiveModalTitle>
                <ResponsiveModalDescription>
                    Share your progress and blockers with the team
                </ResponsiveModalDescription>
            </ResponsiveModalHeader>

            <form onSubmit={formik.handleSubmit} className="space-y-4 mt-4">
                <div className="space-y-2">
                    <div className="flex justify-between">
                        <Label htmlFor="yesterdayText">What did you do yesterday?</Label>
                        <span className="text-xs text-muted-foreground">
                            {formik.values.yesterdayText.length}/2000
                        </span>
                    </div>
                    <Textarea
                        id="yesterdayText"
                        placeholder="Worked on..."
                        className="min-h-[80px] transition-all duration-200 focus:ring-2"
                        {...formik.getFieldProps("yesterdayText")}
                        disabled={formik.isSubmitting}
                    />
                    {formik.touched.yesterdayText && formik.errors.yesterdayText && (
                        <div className="text-sm text-destructive animate-in fade-in-0 slide-in-from-top-1">
                            {formik.errors.yesterdayText}
                        </div>
                    )}
                </div>

                <div className="space-y-2">
                    <div className="flex justify-between">
                        <Label htmlFor="todayText">What will you do today?</Label>
                        <span className="text-xs text-muted-foreground">
                            {formik.values.todayText.length}/2000
                        </span>
                    </div>
                    <Textarea
                        id="todayText"
                        placeholder="Will work on..."
                        className="min-h-[80px] transition-all duration-200 focus:ring-2"
                        {...formik.getFieldProps("todayText")}
                        disabled={formik.isSubmitting}
                    />
                    {formik.touched.todayText && formik.errors.todayText && (
                        <div className="text-sm text-destructive animate-in fade-in-0 slide-in-from-top-1">
                            {formik.errors.todayText}
                        </div>
                    )}
                </div>

                {myBlockers.length > 0 && (
                    <div className="space-y-2 rounded-md border bg-muted/50 p-3">
                        <p className="text-sm font-medium">Your open blockers</p>
                        <div className="space-y-2">
                            {myBlockers.map((blocker) => (
                                <div key={blocker.id} className="flex items-start justify-between gap-3">
                                    <div className="min-w-0">
                                        <p className="text-sm line-clamp-2 break-words">{blocker.text}</p>
                                        <p className="text-xs text-muted-foreground">
                                            {formatBlockerAge(blocker.ageDays)}
                                        </p>
                                    </div>
                                    <Button
                                        type="button"
                                        variant="outline"
                                        size="sm"
                                        className="h-7 px-2 text-xs flex-shrink-0"
                                        onClick={() => handleResolveBlocker(blocker.id)}
                                        disabled={resolvingIds.has(blocker.id)}
                                    >
                                        Resolved
                                    </Button>
                                </div>
                            ))}
                        </div>
                        <p className="text-xs text-muted-foreground">
                            Still blocked? Leave it open. New blockers go in the field below.
                        </p>
                    </div>
                )}

                <div className="space-y-2">
                    <div className="flex justify-between">
                        <Label htmlFor="blockersText">Any blockers?</Label>
                        <span className="text-xs text-muted-foreground">
                            {formik.values.blockersText.length}/1000
                        </span>
                    </div>
                    <Textarea
                        id="blockersText"
                        placeholder="None"
                        className="min-h-[80px] transition-all duration-200 focus:ring-2"
                        {...formik.getFieldProps("blockersText")}
                        disabled={formik.isSubmitting}
                    />
                    {formik.touched.blockersText && formik.errors.blockersText && (
                        <div className="text-sm text-destructive animate-in fade-in-0 slide-in-from-top-1">
                            {formik.errors.blockersText}
                        </div>
                    )}
                </div>

                {error && (
                    <div className="text-sm text-destructive font-medium animate-in fade-in-0">
                        {error}
                    </div>
                )}

                <ResponsiveModalFooter className="gap-2 pt-2">
                    <Button type="button" variant="outline" onClick={onClose}>
                        Cancel
                    </Button>
                    <Button type="submit" disabled={formik.isSubmitting}>
                        {formik.isSubmitting ? "Submitting..." : "Submit"}
                    </Button>
                </ResponsiveModalFooter>
            </form>
        </ResponsiveModal>
    );
}

