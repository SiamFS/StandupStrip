export interface UserResponse {
    id: number;
    name: string;
    email: string;
    demo?: boolean;
}

export interface Team {
    id: number;
    name: string;
    description?: string;
    ownerUserId: number;
    createdAt: string;
    inviteCode?: string;
}

export interface StandupResponse {
    id: number;
    teamId: number;
    userId: number;
    userName: string;
    date: string;
    yesterdayText: string;
    todayText: string;
    blockersText: string;
    createdAt: string;
    updatedAt?: string;
}

export interface StandupSummaryResponse {
    id: number;
    teamId: number;
    date: string;
    summaryText: string;
    generatedByAi: boolean;
    createdAt: string;
    aiModel: string | null;
}

export interface WeeklySummaryResponse {
    id: number;
    teamId: number;
    weekStartDate: string;
    weekEndDate: string;
    summaryText: string;
    sentToOwner: boolean;
    createdAt: string;
    aiModel: string | null;
}

export type BlockerStatus = "OPEN" | "RESOLVED";

export interface BlockerResponse {
    id: number;
    teamId: number;
    standupId: number | null;
    reportedByUserId: number;
    reportedByName: string;
    text: string;
    reportedOn: string;
    ageDays: number;
    status: BlockerStatus;
    resolvedAt: string | null;
    resolvedByUserId: number | null;
    resolvedByName: string | null;
    resolutionNote: string | null;
}

export interface BlockerThemeResponse {
    title: string;
    summary: string;
    blockerIds: number[];
}

export interface BlockerThemesResponse {
    themes: BlockerThemeResponse[];
    openCount: number;
    groupedCount: number;
    omittedCount: number;
    stale: boolean;
    aiAvailable: boolean;
    aiModel: string | null;
    generatedAt: string | null;
    nextRefreshAt: string | null;
}
