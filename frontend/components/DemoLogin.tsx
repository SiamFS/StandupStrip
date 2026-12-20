"use client";

import { useEffect, useState } from "react";
import { toast } from "sonner";
import { Loader2 } from "lucide-react";
import ApiClient from "@/lib/api";
import { ENDPOINTS } from "@/lib/endpoints";
import { useAuth } from "@/context/AuthContext";
import { Button } from "@/components/ui/Button";

type DemoRole = "OWNER" | "MEMBER";

interface DemoStatusResponse {
    enabled: boolean;
}

export default function DemoLogin() {
    const { loginAsDemo } = useAuth();
    const [enabled, setEnabled] = useState(false);
    const [signingIn, setSigningIn] = useState<DemoRole | null>(null);

    useEffect(() => {
        let active = true;

        ApiClient.get<DemoStatusResponse>(ENDPOINTS.AUTH.DEMO)
            .then((response) => {
                if (active) {
                    setEnabled(response?.enabled === true);
                }
            })
            .catch(() => {
                if (active) {
                    setEnabled(false);
                }
            });

        return () => {
            active = false;
        };
    }, []);

    if (!enabled) {
        return null;
    }

    const handleDemoLogin = async (role: DemoRole) => {
        setSigningIn(role);
        try {
            await loginAsDemo(role);
        } catch (error) {
            const message = error instanceof Error ? error.message : "Could not open the demo";
            toast.error(message);
        } finally {
            setSigningIn(null);
        }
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
                    No sign-up needed. A sample team with two weeks of standups and open blockers.
                </p>
            </div>

            <div className="flex flex-col gap-2 sm:flex-row">
                <Button
                    type="button"
                    variant="outline"
                    className="w-full"
                    disabled={signingIn !== null}
                    onClick={() => handleDemoLogin("OWNER")}
                >
                    {signingIn === "OWNER" ? (
                        <>
                            <Loader2 className="h-4 w-4 animate-spin" />
                            Opening demo...
                        </>
                    ) : (
                        "Try as team owner"
                    )}
                </Button>
                <Button
                    type="button"
                    variant="outline"
                    className="w-full"
                    disabled={signingIn !== null}
                    onClick={() => handleDemoLogin("MEMBER")}
                >
                    {signingIn === "MEMBER" ? (
                        <>
                            <Loader2 className="h-4 w-4 animate-spin" />
                            Opening demo...
                        </>
                    ) : (
                        "Try as team member"
                    )}
                </Button>
            </div>
        </div>
    );
}
