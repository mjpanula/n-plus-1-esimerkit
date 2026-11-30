package main

// SQL-kyselyjen laskuri ja lokitus.
//
// Go:ssa ei ole ThreadLocalia. Pyyntökohtainen data kulkee context.Context-
// arvossa, joka välitetään eteenpäin funktiolta toiselle (ja GORMille
// db.WithContext(ctx):llä). Tämä on Go:n idiomaattinen tapa: data liikkuu
// näkyvästi parametreissa, ei "taikana" taustalla.

import (
	"context"
	"log"
	"net/http"
	"sync"
	"time"

	"gorm.io/gorm/logger"
)

// QueryLog kerää yhden pyynnön SQL-lauseet. Mutex suojaa listaa, koska GORM
// voi periaatteessa kutsua lokitusta useasta goroutinesta.
type QueryLog struct {
	mu      sync.Mutex
	queries []string
}

func (q *QueryLog) add(sql string) {
	q.mu.Lock()
	defer q.mu.Unlock()
	q.queries = append(q.queries, sql)
}

func (q *QueryLog) Count() int {
	q.mu.Lock()
	defer q.mu.Unlock()
	return len(q.queries)
}

func (q *QueryLog) First(n int) []string {
	q.mu.Lock()
	defer q.mu.Unlock()
	return q.queries[:min(n, len(q.queries))]
}

// Avaintyyppi kontekstille. Oma tyyppi estää törmäykset muiden pakettien
// avainten kanssa.
type queryLogKey struct{}

func queryLogFrom(ctx context.Context) *QueryLog {
	q, _ := ctx.Value(queryLogKey{}).(*QueryLog)
	return q
}

// withQueryLog on välikerros (middleware), joka lisää jokaisen pyynnön
// kontekstiin oman QueryLogin (vrt. Springin HandlerInterceptor).
// Go:ssa middleware on funktio, joka ottaa http.Handlerin ja palauttaa uuden.
func withQueryLog(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		ctx := context.WithValue(r.Context(), queryLogKey{}, &QueryLog{})
		next.ServeHTTP(w, r.WithContext(ctx))
	})
}

// sqlLogger toteuttaa GORMin logger.Interface-rajapinnan. GORM kutsuu
// Trace-metodia jokaisen SQL-lauseen jälkeen (vrt. Hibernaten
// StatementInspector ja spring.jpa.show-sql=true).
type sqlLogger struct {
	showSQL bool
}

func (l sqlLogger) LogMode(logger.LogLevel) logger.Interface      { return l }
func (l sqlLogger) Info(context.Context, string, ...interface{})  {}
func (l sqlLogger) Warn(context.Context, string, ...interface{})  {}
func (l sqlLogger) Error(context.Context, string, ...interface{}) {}

func (l sqlLogger) Trace(ctx context.Context, begin time.Time, fc func() (string, int64), err error) {
	sql, _ := fc()
	if q := queryLogFrom(ctx); q != nil {
		q.add(sql)
	}
	if l.showSQL {
		log.Printf("[SQL %v] %s", time.Since(begin).Round(time.Microsecond), sql)
	}
}
