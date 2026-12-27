/*
 * Designed and developed by 2026 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// SQLDelight WebWorkerDriver uses one worker per database. Retain the project's
// existing SQLite WASM bundle and the browser's in-memory database.
import sqlite3InitModule from "./sqlite/sqlite3.mjs";

const ready = sqlite3InitModule().then((sqlite3) => {
    const db = new sqlite3.oo1.DB(":memory:", "c");
    db.exec("PRAGMA foreign_keys = ON");
    return db;
});

const transactions = new Map([
    ["begin_transaction", "BEGIN"],
    ["end_transaction", "COMMIT"],
    ["rollback_transaction", "ROLLBACK"],
]);

self.onmessage = async ({ data: { id, action, sql, params } }) => {
    try {
        const db = await ready;
        let values = [];
        if (transactions.has(action)) {
            db.exec(transactions.get(action));
        } else if (action === "exec") {
            const statement = db.prepare(asFts5(sql));
            try {
                (params ?? []).forEach((value, index) => {
                    const binding = /\bMATCH\s+\?/i.test(sql) ? prefixQuery(value) : value;
                    statement.bind(index + 1, typeof binding === "boolean" ? Number(binding) : binding);
                });
                while (statement.step()) values.push(statement.get([]));
                // The driver's execute() reads the number of affected rows from cell 0,0.
                if (!statement.columnCount) values = [[db.changes()]];
            } finally {
                statement.finalize();
            }
        } else {
            throw new Error("Unknown SQLDelight action " + action);
        }
        self.postMessage({ id, results: { values } });
    } catch (failure) {
        self.postMessage({ id, error: { message: String(failure) } });
    }
};

// FTS4 ignores the leading star in the app's *term* query. FTS5 rejects it.
function prefixQuery(query) {
    const term = query.replace(/^\*|\*$/g, "").replaceAll('"', '""');
    return '"' + term + '"*';
}

// This SQLite WASM distribution only includes FTS5, which takes bare column names.
function asFts5(sql) {
    const match = /USING\s+FTS4\s*\(([\s\S]*)\)\s*;?\s*$/i.exec(sql);
    if (!match) return sql;
    const columns = match[1]
        .split(",")
        .map((part) => part.trim())
        .filter((part) => part.length > 0)
        .map((part) => (part.includes("=") ? part : part.split(/\s+/)[0]));
    return `${sql.slice(0, match.index)}USING fts5(${columns.join(", ")})`;
}
