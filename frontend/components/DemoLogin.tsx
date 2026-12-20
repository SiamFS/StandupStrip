"use client";

import { useEffect, useState } from "react";
import { Loader2 } from "lucide-react";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { Button } from "@/components/ui/Button";

type DemoStatus = "checking" | "enabled" | "disabled";

interface DemoAccount {
    role: "OWNER" | "MEMBER";
    name: string;
    email: string;
    password: string;
}

interface DemoInfoResponse {
    enabled: boolean;
    accounts: DemoAccount[];
}

interface DemoLoginProps {
    /** Puts the demo account's email and password into the sign-in form. */
    onFill: (email: string, password: string) => void;
}

// The backend on Render's free tier can take up to a minute to wake up, so a slow
// status check shows a short note instead of leaving the section blank.
const WAKING_NOTE_DELAY_MS = 1500;

const ROLE_LABELS: Record<DemoAccount["role"], string> = {
    OWNER: "team owner",
    MEMBER: "team member",
};

export default function DemoLogin({ onFill }: DemoLoginProps) {
    const [status, setStatus] = useState<DemoStatus>("checking");
    const [showWakingNote, setShowWakingNote] = useState(false);
    const [accounts, setAccounts] = useState<DemoAccount[]>([]);
    const [filled, setFilled] = useState<DemoAccount | null>(null);

    useEffect(() => {
        let active = true;
        const wakingTimer = setTimeout(() => {
            if (active) {
                setShowWakingNote(true);
            }
        }, WAKING_NOTE_DELAY_MS);

        ApiClient.get<DemoInfoResponse>(ENDPOINTS.AUTH.DEMO)
            .then((response) => {
                if (!active) {
                    return;
                }
                const demoAccounts = response?.enabled === true ? response.accounts ?? [] : [];
                setAccounts(demoAccounts);
                setStatus(demoAccounts.length > 0 ? "enabled" : "disabled");
            })
            .catch(() => {
                if (active) {
                    setStatus("disabled");
                }
            })
            .finally(() => clearTimeout(wakingTimer));

        return () => {
            active = false;
            clearTimeout(wakingTimer);
        };
    }, []);

    if (status === "disabled") {
        return null;
    }

    if (status === "checking") {
        if (!showWakingNote) {
            return null;
        }
        return (
            <p className="flex items-center justify-center gap-2 pt-6 text-xs text-muted-foreground" role="status">
                <Loader2 className="h-3 w-3 animate-spin" />
                Waking up the demo server. This can take up to a minute.
            </p>
        );
    }

    const fillAccount = (account: DemoAccount) => {
        onFill(account.email, account.password);
        setFilled(account);
    };

    return (
        <div className="space-y-4 pt-6">
            <div className="relative">
                <div className="absolute inset-0 flex items-center">
                    <span className="w-full border-t" />
                </div>
                <div className="relative flex justify-center">
                    <span className="bg-card px-2 text-xs text-muted-foreground">or</span>
                </div>
            </div>

            <div className="space-y-1 text-center">
                <h2 className="text-sm font-semibold">Explore the demo</h2>
                <p className="text-sm text-muted-foreground">
                    No sign-up needed. Fill in a sample account, then press Sign In.
                </p>
            </div>

            <div className="flex flex-col gap-2 sm:flex-row">
                {accounts.map((account) => (
                    <Button
                        key={account.role}
                        type="button"
                        variant="outline"
                        className="w-full"
                        onClick={() => fillAccount(account)}
                    >
                        Fill in {ROLE_LABELS[account.role]}
                    </Button>
                ))}
            </div>

            {filled && (
                <p className="text-center text-xs text-muted-foreground" role="status">
                    Filled in {filled.name} ({ROLE_LABELS[filled.role]}). Press Sign In.
                </p>
            )}
        </div>
    );
}
