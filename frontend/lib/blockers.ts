import { BlockerResponse } from "./types";

export function formatBlockerAge(ageDays: number): string {
    if (ageDays <= 0) {
        return "Today";
    }
    if (ageDays === 1) {
        return "1 day";
    }
    return `${ageDays} days`;
}

export function canChangeBlocker(
    blocker: BlockerResponse,
    currentUserId: number | null | undefined,
    ownerUserId: number | null | undefined
): boolean {
    if (currentUserId == null) {
        return false;
    }
    return blocker.reportedByUserId === currentUserId || ownerUserId === currentUserId;
}
